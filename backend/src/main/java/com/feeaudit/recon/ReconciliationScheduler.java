package com.feeaudit.recon;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class ReconciliationScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationScheduler.class);

    private final ReconciliationService service;

    ReconciliationScheduler(ReconciliationService service) {
        this.service = service;
    }

    @Scheduled(cron = "${recon.cron:0 0 * * * *}")
    void runScheduled() {
        try {
            service.run();
        } catch (ReconciliationInProgressException e) {
            log.warn("Skipping scheduled run: {}", e.getMessage());
        }
    }
}