package com.railconnect.feedback_service.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TrainRatingSummaryDto {
    private String trainId;
    private double averageOverallRating;
    private double averagePunctualityRating;
    private double averageCleanlinessRating;
    private double averageFoodRating;
    private double averageStaffRating;
    private long totalReviews;
}
