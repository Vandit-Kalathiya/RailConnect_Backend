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
public class RefundDto {
    private String id;
    private String paymentId;
    private String bookingId;
    private String pnr;
    private BigDecimal amount;
    private String gatewayRefundId;
    private String reason;
    private String status;
    private Instant createdAt;
}
