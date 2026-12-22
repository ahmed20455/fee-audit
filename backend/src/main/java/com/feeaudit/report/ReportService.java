package com.feeaudit.report;

import java.util.List;

import com.feeaudit.common.SqlResources;
import com.feeaudit.config.ReconProperties;
import com.feeaudit.domain.AnomalyType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class ReportService {

    private static final int MAX_PAGE_SIZE = 500;
    private static final int MAX_TOP_SELLERS = 100;

    private final JdbcClient jdbc;
    private final SqlResources sql;
    private final ReconProperties props;

    public ReportService(JdbcClient jdbc, SqlResources sql, ReconProperties props) {
        this.jdbc = jdbc;
        this.sql = sql;
        this.props = props;
    }

    public Reports.Summary summary(int topSellers) {
        var totals = jdbc.sql(sql.load("summary_totals"))
                .query(Reports.Totals.class)
                .single();
        var byType = jdbc.sql(sql.load("summary_by_type"))
                .query(Reports.TypeBreakdown.class)
                .list();
        var sellers = jdbc.sql(sql.load("summary_top_sellers"))
                .param("limit", clamp(topSellers, 1, MAX_TOP_SELLERS))
                .query(Reports.SellerAnomalies.class)
                .list();
        return new Reports.Summary(totals, byType, sellers);
    }

    public List<Reports.CategoryRate> categoryRates() {
        return jdbc.sql(sql.load("category_rates"))
                .param("threshold", props.categoryThreshold())
                .query(Reports.CategoryRate.class)
                .list();
    }

    public Reports.AccuracyReport accuracy() {
        var overall = jdbc.sql(sql.load("accuracy_overall"))
                .query(Reports.AccuracyOverall.class)
                .single();
        var byType = jdbc.sql(sql.load("accuracy_by_type"))
                .query(Reports.TypeAccuracy.class)
                .list();
        return new Reports.AccuracyReport(overall, byType);
    }

    public List<Reports.AnomalyView> anomalies(AnomalyType type, String sellerId, int limit, int offset) {
        return jdbc.sql(sql.load("anomalies_search"))
                .param("type", type == null ? null : type.name())
                .param("sellerId", sellerId)
                .param("limit", clamp(limit, 1, MAX_PAGE_SIZE))
                .param("offset", Math.max(offset, 0))
                .query(Reports.AnomalyView.class)
                .list();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}