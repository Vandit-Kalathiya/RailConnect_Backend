package com.railconnect.payment_service.provider;

import com.railconnect.payment_service.domain.RefundStatus;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Map;

/**
 * Normalized result from refundPayment().
 */
public class NormalizedRefundResult {

    private final String providerRefundId;
    private final RefundStatus status;
    private final BigDecimal amount;
    private final String currency;
    private final Map<String, Object> rawResponse;

    public NormalizedRefundResult(String providerRefundId,
                                  RefundStatus status,
                                  BigDecimal amount,
                                  String currency,
                                  Map<String, Object> rawResponse) {
        this.providerRefundId = providerRefundId;
        this.status = status;
        this.amount = amount;
        this.currency = currency;
        this.rawResponse = rawResponse != null ? Collections.unmodifiableMap(rawResponse) : Collections.emptyMap();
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

    public Map<String, Object> getRawResponse() {
        return rawResponse;
    }
}
