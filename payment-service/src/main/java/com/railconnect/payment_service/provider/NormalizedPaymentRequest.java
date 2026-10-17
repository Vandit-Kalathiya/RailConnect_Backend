package com.railconnect.payment_service.provider;

import com.railconnect.payment_service.domain.PaymentMethodType;

import java.math.BigDecimal;

/** Normalized input to initiatePayment() — provider-agnostic payment request. */
public class NormalizedPaymentRequest {

    private final String bookingId;
    private final String internalTransactionId;
    private final BigDecimal amount;
    private final String currency;
    private final PaymentMethodType paymentMethodType;
    private final String idempotencyKey;
    private final String description;

    public NormalizedPaymentRequest(String bookingId, String internalTransactionId,
                                    BigDecimal amount, String currency,
                                    PaymentMethodType paymentMethodType,
                                    String idempotencyKey, String description) {
        this.bookingId = bookingId;
        this.internalTransactionId = internalTransactionId;
        this.amount = amount;
        this.currency = currency;
        this.paymentMethodType = paymentMethodType;
        this.idempotencyKey = idempotencyKey;
        this.description = description;
    }

    public NormalizedPaymentRequest(String internalTransactionId, String bookingId, String pnr,
                                    BigDecimal amount, String currency,
                                    PaymentMethodType paymentMethodType, String idempotencyKey) {
        this(bookingId, internalTransactionId, amount, currency, paymentMethodType, idempotencyKey, pnr);
    }

    public String getBookingId() { return bookingId; }
    public String getInternalTransactionId() { return internalTransactionId; }
    public String getTransactionId() { return internalTransactionId; }
    public String getPnr() { return description; }
    public BigDecimal getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public PaymentMethodType getPaymentMethodType() { return paymentMethodType; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getDescription() { return description; }
}
