package com.railconnect.payment_service.provider;

import com.railconnect.payment_service.domain.PaymentMethodType;
import com.railconnect.payment_service.domain.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

/** Normalized result from getTransactionStatus() — never exposes provider-native types. */
public class NormalizedTransactionStatus {

    private final String providerTransactionId;
    private final PaymentStatus status;
    private final BigDecimal capturedAmount;
    private final BigDecimal refundedAmount;
    private final String currency;
    private final Instant statusAt;
    private final String rawProviderStatus;

    public NormalizedTransactionStatus(String providerTransactionId, PaymentStatus status,
                                       BigDecimal capturedAmount, BigDecimal refundedAmount,
                                       String currency, Instant statusAt, String rawProviderStatus) {
        this.providerTransactionId = providerTransactionId;
        this.status = status;
        this.capturedAmount = capturedAmount;
        this.refundedAmount = refundedAmount;
        this.currency = currency;
        this.statusAt = statusAt;
        this.rawProviderStatus = rawProviderStatus;
    }

    public String getProviderTransactionId() { return providerTransactionId; }
    public PaymentStatus getStatus() { return status; }
    public BigDecimal getCapturedAmount() { return capturedAmount; }
    public BigDecimal getAmount() { return capturedAmount; }
    public BigDecimal getRefundedAmount() { return refundedAmount; }
    public String getCurrency() { return currency; }
    public Instant getStatusAt() { return statusAt; }
    public String getRawProviderStatus() { return rawProviderStatus; }
}
