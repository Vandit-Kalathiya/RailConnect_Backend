package com.railconnect.payment_service.provider;

import java.math.BigDecimal;

/**
 * Normalized result from initiatePayment().
 *
 * clientToken is what the frontend needs to authorize the provider SDK
 * (Razorpay's order_id, or Cashfree's payment_session_id).
 * The backend never uses this token after returning it to the frontend.
 */
public class NormalizedPaymentResult {

    private final String providerTransactionId;  // Razorpay order_id / Cashfree order_id
    private final String clientToken;            // For frontend SDK (Cashfree payment_session_id, Razorpay order_id)
    private final BigDecimal amount;
    private final String currency;
    private final String status;                  // Provider-reported status at initiation

    public NormalizedPaymentResult(String providerTransactionId, String clientToken,
                                   BigDecimal amount, String currency, String status) {
        this.providerTransactionId = providerTransactionId;
        this.clientToken = clientToken;
        this.amount = amount;
        this.currency = currency;
        this.status = status;
    }

    public NormalizedPaymentResult(String providerTransactionId, String clientToken,
                                   com.railconnect.payment_service.domain.PaymentStatus paymentStatus,
                                   java.util.Map<String, Object> rawResponse) {
        this(providerTransactionId, clientToken, null, null, paymentStatus != null ? paymentStatus.name() : "PENDING");
    }

    public String getProviderTransactionId() { return providerTransactionId; }
    public String getClientToken() { return clientToken; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getStatus() { return status; }
    public com.railconnect.payment_service.domain.PaymentStatus getPaymentStatus() {
        return status != null ? com.railconnect.payment_service.domain.PaymentStatus.valueOf(status) : com.railconnect.payment_service.domain.PaymentStatus.PENDING;
    }
}
