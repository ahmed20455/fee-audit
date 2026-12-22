package com.feeaudit.config;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Tunables for the reconciliation job (prefix {@code recon} in application.yml). */
@ConfigurationProperties(prefix = "recon")
public record ReconProperties(
        @DefaultValue("0.01") BigDecimal amountTolerance,
        @DefaultValue("60") int duplicateWindowSeconds,
        @DefaultValue("0.02") BigDecimal categoryThreshold) {

    public ReconProperties {
        if (amountTolerance.signum() < 0) {
            throw new IllegalArgumentException("recon.amount-tolerance must not be negative");
        }
        if (duplicateWindowSeconds < 1) {
            throw new IllegalArgumentException("recon.duplicate-window-seconds must be at least 1");
        }
        if (categoryThreshold.signum() < 0 || categoryThreshold.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("recon.category-threshold must be between 0 and 1");
        }
    }
}