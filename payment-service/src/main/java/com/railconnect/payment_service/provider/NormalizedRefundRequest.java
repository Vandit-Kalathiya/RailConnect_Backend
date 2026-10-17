package com.railconnect.payment_service.provider;

import java.math.BigDecimal;

/**
 * Normalized input for refundPayment() — provider-agnostic refund request.
 */
public class NormalizedRefundRequest {

    private final String transactionId;
    private final String providerTransactionId;
    private final String refundId;
    private final BigDecimal amount;
    private final String currency;
    private final String reason;
    private final String idempotencyKey;

    public NormalizedRefundRequest(String transactionId,
                                   String providerTransactionId,
                                   String refundId,
                                   BigDecimal amount,
                                   String currency,
                                   String reason,
                                   String idempotencyKey) {
        this.transactionId = transactionId;
        this.providerTransactionId = providerTransactionId;
        this.refundId = refundId;
        this.amount = amount;
        this.currency = currency;
        this.reason = reason;
        this.idempotencyKey = idempotencyKey;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public String getProviderTransactionId() {
        return providerTransactionId;
    }

    public String getRefundId() {
        return refundId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getReason() {
        return reason;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }
}
