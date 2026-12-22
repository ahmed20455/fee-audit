package com.feeaudit.report;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Read models returned by the reporting API. */
public final class Reports {

    private Reports() {
    }

    public record Totals(long totalTransactions, BigDecimal totalFeesCharged,
                         long flaggedTransactions, long flaggedSellers) {
    }

    public record TypeBreakdown(String type, long anomalyCount, BigDecimal feeImpact) {
    }

    public record SellerAnomalies(String sellerId, long anomalyCount) {
    }

    public record Summary(Totals totals, List<TypeBreakdown> byType, List<SellerAnomalies> topSellers) {
    }

    public record CategoryRate(String category, long txnCount, long flaggedCount,
                               BigDecimal discrepancyRate, boolean breached) {
    }

    public record AccuracyOverall(long labelled, long flagged, long truePositives,
                                  BigDecimal recallScore, BigDecimal precisionScore) {
    }

    public record TypeAccuracy(String anomalyType, long labelled, long detected, BigDecimal recallScore) {
    }

    public record AccuracyReport(AccuracyOverall overall, List<TypeAccuracy> byType) {
    }

    public record AnomalyView(long id, UUID txnId, String sellerId, String type,
                              BigDecimal expectedFee, BigDecimal chargedFee, OffsetDateTime detectedAt) {
    }
}