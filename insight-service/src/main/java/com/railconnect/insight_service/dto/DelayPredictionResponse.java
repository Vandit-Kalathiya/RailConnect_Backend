package com.railconnect.insight_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DelayPredictionResponse {
    private String trainNumber;
    private String origin;
    private String destination;
    private int estimatedDelayMinutes;
    private String delayRisk; // "LOW", "MEDIUM", "HIGH"
    private double onTimeProbability;
    private String explanation;
}
