package com.railconnect.insight_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PricingPredictionResponse {
    private String trainId;
    private String travelClass;
    private BigDecimal baseFare;
    private BigDecimal predictedFare;
    private double surgeMultiplier;
    private String demandLevel; // "LOW", "MEDIUM", "HIGH", "PEAK"
    private String recommendation;
}
