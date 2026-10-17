package com.railconnect.payment_service.provider;

import java.math.BigDecimal;

/** Result of capturePayment(). */
public class NormalizedCaptureResult {

    private final String providerTransactionId;
    private final BigDecimal capturedAmount;
    private final String currency;
    private final boolean successful;

    public NormalizedCaptureResult(String providerTransactionId, BigDecimal capturedAmount,
                                   String currency, boolean successful) {
        this.providerTransactionId = providerTransactionId;
        this.capturedAmount = capturedAmount;
        this.currency = currency;
        this.successful = successful;
    }

    public NormalizedCaptureResult(String providerTransactionId, BigDecimal capturedAmount,
                                   String currency, com.railconnect.payment_service.domain.PaymentStatus status) {
        this(providerTransactionId, capturedAmount, currency, status == com.railconnect.payment_service.domain.PaymentStatus.CAPTURED);
    }

    public String getProviderTransactionId() { return providerTransactionId; }
    public BigDecimal getCapturedAmount() { return capturedAmount; }
    public String getCurrency() { return currency; }
    public boolean isSuccessful() { return successful; }
}
