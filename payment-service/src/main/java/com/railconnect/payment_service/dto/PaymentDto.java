package com.railconnect.payment_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentDto {
    private String id;
    private String bookingId;
    private String pnr;
    private String userId;
    private BigDecimal amount;
    private String currency;
    private String paymentGateway;
    private String gatewayOrderId;
    private String gatewayPaymentId;
    private String status;
    private String paymentMethod;
    private Instant createdAt;
    private Instant updatedAt;
}
