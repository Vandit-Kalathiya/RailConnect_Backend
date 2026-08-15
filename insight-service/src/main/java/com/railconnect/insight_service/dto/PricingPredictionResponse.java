package com.railconnect.insight_service.dto;

import java.math.BigDecimal;

public class PricingPredictionResponse {
    private String trainId;
    private String travelClass;
    private BigDecimal baseFare;
    private BigDecimal predictedFare;
    private double surgeMultiplier;
    private String demandLevel; // "LOW", "MEDIUM", "HIGH", "PEAK"
    private String recommendation;

    public PricingPredictionResponse() {}

    public PricingPredictionResponse(String trainId, String travelClass, BigDecimal baseFare, BigDecimal predictedFare, double surgeMultiplier, String demandLevel, String recommendation) {
        this.trainId = trainId;
        this.travelClass = travelClass;
        this.baseFare = baseFare;
        this.predictedFare = predictedFare;
        this.surgeMultiplier = surgeMultiplier;
        this.demandLevel = demandLevel;
        this.recommendation = recommendation;
    }

    public String getTrainId() {
        return trainId;
    }

    public void setTrainId(String trainId) {
        this.trainId = trainId;
    }

    public String getTravelClass() {
        return travelClass;
    }

    public void setTravelClass(String travelClass) {
        this.travelClass = travelClass;
    }

    public BigDecimal getBaseFare() {
        return baseFare;
    }

    public void setBaseFare(BigDecimal baseFare) {
        this.baseFare = baseFare;
    }

    public BigDecimal getPredictedFare() {
        return predictedFare;
    }

    public void setPredictedFare(BigDecimal predictedFare) {
        this.predictedFare = predictedFare;
    }

    public double getSurgeMultiplier() {
        return surgeMultiplier;
    }

    public void setSurgeMultiplier(double surgeMultiplier) {
        this.surgeMultiplier = surgeMultiplier;
    }

    public String getDemandLevel() {
        return demandLevel;
    }

    public void setDemandLevel(String demandLevel) {
        this.demandLevel = demandLevel;
    }

    public String getRecommendation() {
        return recommendation;
    }

    public void setRecommendation(String recommendation) {
        this.recommendation = recommendation;
    }
}
