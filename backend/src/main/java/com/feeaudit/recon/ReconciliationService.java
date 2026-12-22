package com.feeaudit.recon;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;

import com.feeaudit.common.SqlResources;
import com.feeaudit.config.ReconProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Rebuilds the anomalies table from the transaction ledger. Each run is atomic: readers see either
 * the previous results or the new ones, never a half-written set.
 */
@Service
public class ReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);

    private final JdbcClient jdbc;
    private final TransactionTemplate transactions;
    private final SqlResources sql;
    private final ReconProperties props;
    private final ApplicationEventPublisher events;
    private final ReentrantLock runLock = new ReentrantLock();

    public ReconciliationService(JdbcClient jdbc, TransactionTemplate transactions, SqlResources sql,
                                 ReconProperties props, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.sql = sql;
        this.props = props;
        this.events = events;
    }

    /** Runs a full reconciliation, or fails fast if one is already running. */
    public ReconciliationResult run() {
        if (!runLock.tryLock()) {
            throw new ReconciliationInProgressException();
        }
        try {
            Instant started = Instant.now();
            Detected detected = Objects.requireNonNull(transactions.execute(status -> detect()));
            Instant finished = Instant.now();

            var result = new ReconciliationResult(
                    detected.feeMismatches(),
                    detected.duplicates(),
                    detected.feeMismatches() + detected.duplicates(),
                    Duration.between(started, finished).toMillis(),
                    finished);
            log.info("Reconciliation finished: {} fee mismatches, {} duplicates in {} ms",
                    result.feeMismatches(), result.duplicates(), result.durationMs());

            // Published after the transaction has committed, so listeners always see the new results.
            events.publishEvent(new ReconciliationCompleted(result));
            return result;
        } finally {
            runLock.unlock();
        }
    }

    private Detected detect() {
        jdbc.sql("DELETE FROM anomalies").update();

        int feeMismatches = jdbc.sql(sql.load("fee_mismatches"))
                .param("tolerance", props.amountTolerance())
                .update();
        int duplicates = jdbc.sql(sql.load("duplicates"))
                .param("windowSeconds", props.duplicateWindowSeconds())
                .update();
        return new Detected(feeMismatches, duplicates);
    }

    private record Detected(int feeMismatches, int duplicates) {
    }
}