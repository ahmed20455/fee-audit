package com.feeaudit.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.feeaudit.config.AlertProperties;
import com.feeaudit.config.ReconProperties;
import com.feeaudit.recon.ReconciliationCompleted;
import com.feeaudit.recon.ReconciliationResult;
import com.feeaudit.report.ReportService;
import com.feeaudit.report.Reports;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AlertServiceTest {

    private static final ReconciliationCompleted EVENT = new ReconciliationCompleted(
            new ReconciliationResult(260, 100, 360, 127, Instant.parse("2026-12-23T00:00:00Z")));

    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<String> body = new AtomicReference<>();
    private final AtomicReference<Headers> headers = new AtomicReference<>();

    private HttpServer server;
    private ReportService reports;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/hook", exchange -> {
            requests.incrementAndGet();
            headers.set(exchange.getRequestHeaders());
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();

        reports = mock(ReportService.class);
        when(reports.categoryRates()).thenReturn(List.of(
                new Reports.CategoryRate("sports", 1378, 50, new BigDecimal("0.0363"), true),
                new Reports.CategoryRate("books", 1630, 41, new BigDecimal("0.0252"), false)));
        when(reports.summary(3)).thenReturn(new Reports.Summary(
                new Reports.Totals(12_100, new BigDecimal("5610481.13"), 360, 139),
                List.of(new Reports.TypeBreakdown("OVERCHARGE", 126, new BigDecimal("17857.16"))),
                List.of(new Reports.SellerAnomalies("S0073", 26),
                        new Reports.SellerAnomalies("@everyone", 3))));
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void sendsOneJsonAlertWithKnownLengthAndNoMentions() {
        serviceFor(hookUrl()).onReconciliationCompleted(EVENT);

        assertThat(requests.get()).isEqualTo(1);
        assertThat(body.get())
                .startsWith("{\"content\":\"Fee audit: 360 anomalies flagged")
                .contains("sports 3.63%")
                .doesNotContain("books")
                .contains("S0073 (26)")
                .doesNotContain("@everyone")
                .endsWith("\"allowed_mentions\":{\"parse\":[]}}");

        // A known Content-Length (not chunked) is what simple receivers and proxies expect.
        assertThat(headers.get().getFirst("Content-Length"))
                .isEqualTo(String.valueOf(body.get().getBytes(StandardCharsets.UTF_8).length));
        assertThat(headers.get().getFirst("Transfer-Encoding")).isNull();
    }

    @Test
    void doesNotRepeatAnAlertWhoseContentHasNotChanged() {
        AlertService service = serviceFor(hookUrl());

        service.onReconciliationCompleted(EVENT);
        service.onReconciliationCompleted(EVENT);

        assertThat(requests.get()).isEqualTo(1);
    }

    @Test
    void sendsNothingWhenNoCategoryIsOverTheThreshold() {
        when(reports.categoryRates()).thenReturn(List.of(
                new Reports.CategoryRate("books", 1630, 41, new BigDecimal("0.0252"), false)));

        serviceFor(hookUrl()).onReconciliationCompleted(EVENT);

        assertThat(requests.get()).isZero();
    }

    @Test
    void neverThrowsWhenTheWebhookIsUnreachable() throws IOException {
        int closedPort;
        try (var socket = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
            closedPort = socket.getLocalPort();
        }
        AlertService service = serviceFor("http://127.0.0.1:" + closedPort + "/hook");

        assertThatCode(() -> service.onReconciliationCompleted(EVENT)).doesNotThrowAnyException();
    }

    private String hookUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/hook";
    }

    private AlertService serviceFor(String url) {
        return new AlertService(
                new AlertProperties(url, Duration.ofSeconds(3)),
                new ReconProperties(new BigDecimal("0.01"), 60, new BigDecimal("0.035")),
                reports);
    }
}