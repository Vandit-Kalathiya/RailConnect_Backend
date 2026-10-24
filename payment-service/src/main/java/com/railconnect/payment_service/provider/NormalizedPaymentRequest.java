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
    private final String customerName;
    private final String customerEmail;
    private final String customerPhone;
    private final String notifyUrl;

    public NormalizedPaymentRequest(String bookingId, String internalTransactionId,
                                    BigDecimal amount, String currency,
                                    PaymentMethodType paymentMethodType,
                                    String idempotencyKey, String description) {
        this(bookingId, internalTransactionId, amount, currency, paymentMethodType, idempotencyKey,
                description, null, null, null, null);
    }

    public NormalizedPaymentRequest(String internalTransactionId, String bookingId, String pnr,
                                    BigDecimal amount, String currency,
                                    PaymentMethodType paymentMethodType, String idempotencyKey) {
        this(bookingId, internalTransactionId, amount, currency, paymentMethodType, idempotencyKey, pnr);
    }

    public NormalizedPaymentRequest(String bookingId, String internalTransactionId,
                                    BigDecimal amount, String currency,
                                    PaymentMethodType paymentMethodType,
                                    String idempotencyKey, String description,
                                    String customerName, String customerEmail, String customerPhone,
                                    String notifyUrl) {
        this.bookingId = bookingId;
        this.internalTransactionId = internalTransactionId;
        this.amount = amount;
        this.currency = currency;
        this.paymentMethodType = paymentMethodType;
        this.idempotencyKey = idempotencyKey;
        this.description = description;
        this.customerName = customerName;
        this.customerEmail = customerEmail;
        this.customerPhone = customerPhone;
        this.notifyUrl = notifyUrl;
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
    public String getCustomerName() { return customerName; }
    public String getCustomerEmail() { return customerEmail; }
    public String getCustomerPhone() { return customerPhone; }
    public String getNotifyUrl() { return notifyUrl; }
}
