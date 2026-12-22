package com.feeaudit.alert;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import com.feeaudit.config.AlertProperties;
import com.feeaudit.config.ReconProperties;
import com.feeaudit.recon.ReconciliationCompleted;
import com.feeaudit.recon.ReconciliationResult;
import com.feeaudit.report.ReportService;
import com.feeaudit.report.Reports;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.core.NestedExceptionUtils;

/**
 * Sends a webhook alert when a reconciliation run leaves categories above the discrepancy threshold.
 * Runs asynchronously and never lets a delivery failure affect reconciliation.
 */
@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);
    private static final int MAX_MESSAGE_LENGTH = 1_900;   // Discord rejects messages over 2,000 characters

    private final AlertProperties props;
    private final ReconProperties reconProps;
    private final ReportService reports;
    private final RestClient client;
    private final AtomicReference<String> lastFingerprint = new AtomicReference<>();

    public AlertService(AlertProperties props, ReconProperties reconProps, ReportService reports) {
        this.props = props;
        this.reconProps = reconProps;
        this.reports = reports;

        var httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)   // avoid the h2c upgrade attempt on plain http
                .connectTimeout(props.timeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(props.timeout());
        this.client = RestClient.builder().requestFactory(requestFactory).build();
    }

    @Async
    @EventListener
    public void onReconciliationCompleted(ReconciliationCompleted event) {
        try {
            handle(event.result());
        } catch (RestClientResponseException e) {
            log.warn("Alert webhook rejected the message (HTTP {})", e.getStatusCode().value());
        } catch (RuntimeException e) {
            // Log the type only: exception messages can contain the webhook URL, which holds a secret token.
              Throwable cause = NestedExceptionUtils.getMostSpecificCause(e);
            log.warn("Alert delivery failed: {} (cause: {})",
                    e.getClass().getSimpleName(), cause.getClass().getSimpleName());
        }
    }

    private void handle(ReconciliationResult result) {
        List<Reports.CategoryRate> breached = reports.categoryRates().stream()
                .filter(Reports.CategoryRate::breached)
                .toList();
        if (breached.isEmpty()) {
            log.info("No category above the {} threshold; no alert sent", percent(reconProps.categoryThreshold()));
            return;
        }

        String fingerprint = result.totalFlagged() + ":" + breached.stream()
                .map(Reports.CategoryRate::category)
                .sorted()
                .collect(Collectors.joining(","));
        if (fingerprint.equals(lastFingerprint.get())) {
            log.info("Alert content unchanged since the last run; skipping");
            return;
        }

        deliver(buildMessage(result, breached));
        lastFingerprint.set(fingerprint);
    }

    private String buildMessage(ReconciliationResult result, List<Reports.CategoryRate> breached) {
        Reports.Summary summary = reports.summary(3);
        BigDecimal feeImpact = summary.byType().stream()
                .map(Reports.TypeBreakdown::feeImpact)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(0, RoundingMode.HALF_UP);

        var text = new StringBuilder()
                .append("Fee audit: ").append(result.totalFlagged()).append(" anomalies flagged (")
                .append(result.feeMismatches()).append(" fee mismatches, ")
                .append(result.duplicates()).append(" duplicate charges)\n")
                .append("Categories above ").append(percent(reconProps.categoryThreshold())).append(": ")
                .append(breached.stream()
                        .map(c -> safe(c.category()) + " " + percent(c.discrepancyRate()))
                        .collect(Collectors.joining(", ")))
                .append('\n')
                .append("Estimated fee impact: INR ").append(feeImpact.toPlainString());

        if (!summary.topSellers().isEmpty()) {
            text.append("\nTop sellers: ").append(summary.topSellers().stream()
                    .map(s -> safe(s.sellerId()) + " (" + s.anomalyCount() + ")")
                    .collect(Collectors.joining(", ")));
        }
        return text.length() > MAX_MESSAGE_LENGTH ? text.substring(0, MAX_MESSAGE_LENGTH) : text.toString();
    }

    private void deliver(String message) {
        Optional<URI> webhook = props.webhook();
        if (webhook.isEmpty()) {
            log.info("Alert webhook not configured; the alert would have been:\n{}", message);
            return;
        }
        URI uri = webhook.get();
        client.post()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payloadFor(uri, message))
                .retrieve()
                .toBodilessEntity();
        log.info("Alert delivered to webhook");
    }

    /** Slack expects {"text": ...}; Discord expects {"content": ...} and can be told never to ping anyone. */
    private static Map<String, Object> payloadFor(URI uri, String message) {
        if ("hooks.slack.com".equalsIgnoreCase(uri.getHost())) {
            return Map.of("text", message);
        }
        return Map.of("content", message, "allowed_mentions", Map.of("parse", List.of()));
    }

    /** Seller IDs and categories originate from uploaded files, so they are untrusted. */
    private static String safe(String value) {
        String cleaned = value.replaceAll("[^A-Za-z0-9_.\\-]", "?");
        return cleaned.length() > 30 ? cleaned.substring(0, 30) : cleaned;
    }

    private static String percent(BigDecimal ratio) {
        return ratio.movePointRight(2).setScale(2, RoundingMode.HALF_UP).toPlainString() + "%";
    }
}