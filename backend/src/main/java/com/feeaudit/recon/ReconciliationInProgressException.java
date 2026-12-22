package com.feeaudit.recon;

public class ReconciliationInProgressException extends RuntimeException {

    public ReconciliationInProgressException() {
        super("A reconciliation run is already in progress");
    }
}