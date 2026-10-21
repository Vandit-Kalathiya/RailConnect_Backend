package com.railconnect.payment_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InitiatePaymentResponse {
    private String paymentId;
    private String bookingId;
    private String pnr;
    private BigDecimal amount;
    private String currency;
    private String paymentGateway;
    private String gatewayOrderId;
    private String status;
    private String keyId;

    public InitiatePaymentResponse(String paymentId, String bookingId, String pnr, BigDecimal amount, String currency, String paymentGateway, String gatewayOrderId, String status) {
        this(paymentId, bookingId, pnr, amount, currency, paymentGateway, gatewayOrderId, status, null);
    }
}
