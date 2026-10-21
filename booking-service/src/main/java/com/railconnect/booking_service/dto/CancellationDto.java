package com.railconnect.booking_service.dto;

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
public class CancellationDto {
    private String id;
    private String bookingId;
    private String pnr;
    private String reason;
    private BigDecimal refundAmount;
    private BigDecimal cancellationFee;
    private Instant cancelledAt;
}
