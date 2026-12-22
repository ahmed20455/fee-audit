package com.feeaudit.report;

import java.util.List;

import com.feeaudit.domain.AnomalyType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ReportController {

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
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
}