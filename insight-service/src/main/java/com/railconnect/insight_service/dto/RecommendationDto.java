package com.railconnect.insight_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecommendationDto {
    private String trainId;
    private String trainNumber;
    private String trainName;
    private String origin;
    private String destination;
    private double matchScore;
    private String reason;
}
