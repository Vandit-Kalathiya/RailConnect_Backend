package com.railconnect.feedback_service.dto;

public class TrainRatingSummaryDto {
    private String trainId;
    private double averageOverallRating;
    private double averagePunctualityRating;
    private double averageCleanlinessRating;
    private double averageFoodRating;
    private double averageStaffRating;
    private long totalReviews;

    public TrainRatingSummaryDto() {}

    public TrainRatingSummaryDto(String trainId, double averageOverallRating, double averagePunctualityRating, double averageCleanlinessRating, double averageFoodRating, double averageStaffRating, long totalReviews) {
        this.trainId = trainId;
        this.averageOverallRating = averageOverallRating;
        this.averagePunctualityRating = averagePunctualityRating;
        this.averageCleanlinessRating = averageCleanlinessRating;
        this.averageFoodRating = averageFoodRating;
        this.averageStaffRating = averageStaffRating;
        this.totalReviews = totalReviews;
    }

    public String getTrainId() {
        return trainId;
    }

    public void setTrainId(String trainId) {
        this.trainId = trainId;
    }

    public double getAverageOverallRating() {
        return averageOverallRating;
    }

    public void setAverageOverallRating(double averageOverallRating) {
        this.averageOverallRating = averageOverallRating;
    }

    public double getAveragePunctualityRating() {
        return averagePunctualityRating;
    }

    public void setAveragePunctualityRating(double averagePunctualityRating) {
        this.averagePunctualityRating = averagePunctualityRating;
    }

    public double getAverageCleanlinessRating() {
        return averageCleanlinessRating;
    }

    public void setAverageCleanlinessRating(double averageCleanlinessRating) {
        this.averageCleanlinessRating = averageCleanlinessRating;
    }

    public double getAverageFoodRating() {
        return averageFoodRating;
    }

    public void setAverageFoodRating(double averageFoodRating) {
        this.averageFoodRating = averageFoodRating;
    }

    public double getAverageStaffRating() {
        return averageStaffRating;
    }

    public void setAverageStaffRating(double averageStaffRating) {
        this.averageStaffRating = averageStaffRating;
    }

    public long getTotalReviews() {
        return totalReviews;
    }

    public void setTotalReviews(long totalReviews) {
        this.totalReviews = totalReviews;
    }
}
