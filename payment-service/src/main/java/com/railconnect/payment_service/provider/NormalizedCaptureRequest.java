package com.railconnect.payment_service.provider;

import java.math.BigDecimal;

/** Input to capturePayment() — used by authorize-then-capture flows (primarily cards). */
public class NormalizedCaptureRequest {

    private final String providerTransactionId;
    private final BigDecimal amount;
    private final String currency;
    private final String idempotencyKey;

    public NormalizedCaptureRequest(String providerTransactionId, BigDecimal amount,
                                    String currency, String idempotencyKey) {
        this.providerTransactionId = providerTransactionId;
        this.amount = amount;
        this.currency = currency;
        this.idempotencyKey = idempotencyKey;
    }

    public String getProviderTransactionId() { return providerTransactionId; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getIdempotencyKey() { return idempotencyKey; }
}
