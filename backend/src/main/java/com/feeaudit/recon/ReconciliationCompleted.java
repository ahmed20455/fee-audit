package com.feeaudit.recon;

/** Published after every successful reconciliation run. */
public record ReconciliationCompleted(ReconciliationResult result) {
}