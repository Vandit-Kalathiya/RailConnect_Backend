package com.railconnect.insight_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PricingPredictionRequest {
    private String trainId;
    private String trainNumber;
    private String origin;
    private String destination;
    private LocalDate travelDate;
    private String travelClass;
    private BigDecimal baseFare;
}
