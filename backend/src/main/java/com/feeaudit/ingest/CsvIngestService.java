package com.feeaudit.ingest;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Loads a transactions CSV into the ledger. Bad rows are rejected individually and reported;
 * rows whose txn_id already exists are skipped, so re-uploading a file is harmless.
 */
@Service
public class CsvIngestService {

    private static final Logger log = LoggerFactory.getLogger(CsvIngestService.class);

    private static final int BATCH_SIZE = 1_000;
    private static final int MAX_REPORTED_ERRORS = 10;
    private static final List<String> REQUIRED_COLUMNS = List.of(
            "txn_id", "seller_id", "sku", "category", "sale_amount", "charged_fee", "txn_time");
    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreEmptyLines(true)
            .setTrim(true)
            .build();
    private static final String INSERT_SQL = """
            INSERT INTO transactions (txn_id, seller_id, sku, category, sale_amount, charged_fee, txn_time)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (txn_id) DO NOTHING
            """;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    public CsvIngestService(JdbcTemplate jdbc, TransactionTemplate transactions) {
        this.jdbc = jdbc;
        this.transactions = transactions;
    }

    public IngestResult ingest(InputStream source) {
        try (var parser = CSVParser.parse(new InputStreamReader(source, StandardCharsets.UTF_8), FORMAT)) {
            requireColumns(parser.getHeaderNames());
            Set<String> categories = Set.copyOf(
                    jdbc.queryForList("SELECT category FROM fee_rules", String.class));
            IngestResult result = Objects.requireNonNull(
                    transactions.execute(status -> load(parser, categories)));
            log.info("Ingest finished: read={}, inserted={}, alreadyPresent={}, rejected={}",
                    result.rowsRead(), result.inserted(), result.alreadyPresent(), result.rejected());
            return result;
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read CSV", e);
        }
    }

    private IngestResult load(CSVParser parser, Set<String> categories) {
        long read = 0;
        long inserted = 0;
        long rejected = 0;
        var errors = new ArrayList<String>();
        var batch = new ArrayList<Object[]>(BATCH_SIZE);

        for (CSVRecord row : parser) {
            read++;
            try {
                batch.add(toArgs(row, categories));
            } catch (IllegalArgumentException | DateTimeException e) {
                rejected++;
                if (errors.size() < MAX_REPORTED_ERRORS) {
                    errors.add("record " + row.getRecordNumber() + ": " + e.getMessage());
                }
            }
            if (batch.size() == BATCH_SIZE) {
                inserted += flush(batch);
            }
        }
        inserted += flush(batch);
        return new IngestResult(read, inserted, read - rejected - inserted, rejected, List.copyOf(errors));
    }

    private int flush(List<Object[]> batch) {
        if (batch.isEmpty()) {
            return 0;
        }
        int[] counts = jdbc.batchUpdate(INSERT_SQL, batch);
        batch.clear();
        return Arrays.stream(counts).filter(c -> c > 0).sum();
    }

    private static Object[] toArgs(CSVRecord row, Set<String> categories) {
        String category = row.get("category");
        if (!categories.contains(category)) {
            throw new IllegalArgumentException("unknown category '" + category + "'");
        }
        BigDecimal saleAmount = new BigDecimal(row.get("sale_amount"));
        BigDecimal chargedFee = new BigDecimal(row.get("charged_fee"));
        if (saleAmount.signum() <= 0) {
            throw new IllegalArgumentException("sale_amount must be positive");
        }
        if (chargedFee.signum() < 0) {
            throw new IllegalArgumentException("charged_fee must not be negative");
        }
        return new Object[] {
                UUID.fromString(row.get("txn_id")),
                row.get("seller_id"),
                row.get("sku"),
                category,
                saleAmount,
                chargedFee,
                LocalDateTime.parse(row.get("txn_time").replace(' ', 'T'))
        };
    }

    private static void requireColumns(List<String> header) {
        List<String> missing = REQUIRED_COLUMNS.stream().filter(c -> !header.contains(c)).toList();
        if (!missing.isEmpty()) {
            throw new InvalidCsvException("CSV is missing required columns: " + missing);
        }
    }
}