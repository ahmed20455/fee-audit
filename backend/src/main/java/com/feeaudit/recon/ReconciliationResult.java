package com.feeaudit.recon;

import java.time.Instant;

public record ReconciliationResult(
        int feeMismatches,
        int duplicates,
        int totalFlagged,
        long durationMs,
        Instant finishedAt) {
}