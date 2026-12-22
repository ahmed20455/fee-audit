package com.feeaudit.report;

import java.util.List;

import com.feeaudit.domain.AnomalyType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api")
public class ReportController {

    private final ReportService reports;
    private final AnomalyCsvExporter exporter;

    public ReportController(ReportService reports, AnomalyCsvExporter exporter) {
        this.reports = reports;
        this.exporter = exporter;
    }

    @GetMapping("/summary")
    public Reports.Summary summary(
            @RequestParam(name = "topSellers", defaultValue = "10") int topSellers) {
        return reports.summary(topSellers);
    }

    @GetMapping("/categories")
    public List<Reports.CategoryRate> categories() {
        return reports.categoryRates();
    }

    @GetMapping("/accuracy")
    public Reports.AccuracyReport accuracy() {
        return reports.accuracy();
    }

    @GetMapping("/anomalies")
    public List<Reports.AnomalyView> anomalies(
            @RequestParam(name = "type", required = false) AnomalyType type,
            @RequestParam(name = "sellerId", required = false) String sellerId,
            @RequestParam(name = "limit", defaultValue = "50") int limit,
            @RequestParam(name = "offset", defaultValue = "0") int offset) {
        return reports.anomalies(type, sellerId, limit, offset);
    }

    /** Streams every anomaly as CSV, so large result sets never sit fully in memory. */
    @GetMapping(value = "/report.csv", produces = "text/csv")
    public ResponseEntity<StreamingResponseBody> exportCsv() {
        StreamingResponseBody body = exporter::write;
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"fee-anomalies.csv\"")
                .header("X-Content-Type-Options", "nosniff")
                .body(body);
    }
}