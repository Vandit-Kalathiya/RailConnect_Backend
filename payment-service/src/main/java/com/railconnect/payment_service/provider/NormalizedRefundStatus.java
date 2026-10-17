package com.railconnect.payment_service.provider;

import com.railconnect.payment_service.domain.RefundStatus;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Normalized status of a refund query from getRefundStatus().
 */
public class NormalizedRefundStatus {

    private final String providerRefundId;
    private final RefundStatus status;
    private final BigDecimal amount;
    private final String currency;
    private final String failureReason;
    private final Instant processedAt;

    public NormalizedRefundStatus(String providerRefundId,
                                  RefundStatus status,
                                  BigDecimal amount,
                                  String currency,
                                  String failureReason,
                                  Instant processedAt) {
        this.providerRefundId = providerRefundId;
        this.status = status;
        this.amount = amount;
        this.currency = currency;
        this.failureReason = failureReason;
        this.processedAt = processedAt;
    }

    public String getProviderRefundId() {
        return providerRefundId;
    }

    public RefundStatus getStatus() {
        return status;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
