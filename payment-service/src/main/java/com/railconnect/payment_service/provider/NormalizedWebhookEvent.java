package com.railconnect.payment_service.provider;

import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;

/**
 * Provider-agnostic normalized representation of an incoming webhook event.
 */
public class NormalizedWebhookEvent {

    private final String eventType;
    private final String providerEventId;
    private final String providerTransactionId;
    private final String providerRefundId;
    private final BigDecimal amount;
    private final String currency;
    private final PaymentStatus paymentStatus;
    private final RefundStatus refundStatus;
    private final Map<String, Object> rawPayload;
    private final Instant eventTimestamp;
    private final String paymentMethodRaw;
    private final String failureReason;

    public NormalizedWebhookEvent(String eventType,
                                  String providerEventId,
                                  String providerTransactionId,
                                  String providerRefundId,
                                  BigDecimal amount,
                                  String currency,
                                  PaymentStatus paymentStatus,
                                  RefundStatus refundStatus,
                                  Map<String, Object> rawPayload,
                                  Instant eventTimestamp) {
        this(eventType, providerEventId, providerTransactionId, providerRefundId, amount, currency,
                paymentStatus, refundStatus, rawPayload, eventTimestamp, null, null);
    }

    public NormalizedWebhookEvent(String eventType,
                                  String providerEventId,
                                  String providerTransactionId,
                                  String providerRefundId,
                                  BigDecimal amount,
                                  String currency,
                                  PaymentStatus paymentStatus,
                                  RefundStatus refundStatus,
                                  Map<String, Object> rawPayload,
                                  Instant eventTimestamp,
                                  String paymentMethodRaw,
                                  String failureReason) {
        this.eventType = eventType;
        this.providerEventId = providerEventId;
        this.providerTransactionId = providerTransactionId;
        this.providerRefundId = providerRefundId;
        this.amount = amount;
        this.currency = currency;
        this.paymentStatus = paymentStatus;
        this.refundStatus = refundStatus;
        this.rawPayload = rawPayload != null ? Collections.unmodifiableMap(rawPayload) : Collections.emptyMap();
        this.eventTimestamp = eventTimestamp != null ? eventTimestamp : Instant.now();
        this.paymentMethodRaw = paymentMethodRaw;
        this.failureReason = failureReason;
    }

    public String getEventType() {
        return eventType;
    }

    public String getProviderEventId() {
        return providerEventId;
    }

    public String getProviderTransactionId() {
        return providerTransactionId;
    }

    public String getProviderRefundId() {
        return providerRefundId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public PaymentStatus getPaymentStatus() {
        return paymentStatus;
    }

    public RefundStatus getRefundStatus() {
        return refundStatus;
    }

    public Map<String, Object> getRawPayload() {
        return rawPayload;
    }

    public Instant getEventTimestamp() {
        return eventTimestamp;
    }

    /** Provider-native instrument used (e.g. {@code upi}, {@code card}), when reported. */
    public String getPaymentMethodRaw() {
        return paymentMethodRaw;
    }

    /** Human-readable decline reason supplied by the provider, when present. */
    public String getFailureReason() {
        return failureReason;
    }
}
