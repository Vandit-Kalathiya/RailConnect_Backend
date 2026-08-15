package com.railconnect.insight_service.dto;

public class DelayPredictionResponse {
    private String trainNumber;
    private String origin;
    private String destination;
    private int estimatedDelayMinutes;
    private String delayRisk; // "LOW", "MEDIUM", "HIGH"
    private double onTimeProbability;
    private String explanation;

    public DelayPredictionResponse() {}

    public DelayPredictionResponse(String trainNumber, String origin, String destination, int estimatedDelayMinutes, String delayRisk, double onTimeProbability, String explanation) {
        this.trainNumber = trainNumber;
        this.origin = origin;
        this.destination = destination;
        this.estimatedDelayMinutes = estimatedDelayMinutes;
        this.delayRisk = delayRisk;
        this.onTimeProbability = onTimeProbability;
        this.explanation = explanation;
    }

    public String getTrainNumber() {
        return trainNumber;
    }

    public void setTrainNumber(String trainNumber) {
        this.trainNumber = trainNumber;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public int getEstimatedDelayMinutes() {
        return estimatedDelayMinutes;
    }

    public void setEstimatedDelayMinutes(int estimatedDelayMinutes) {
        this.estimatedDelayMinutes = estimatedDelayMinutes;
    }

    public String getDelayRisk() {
        return delayRisk;
    }

    public void setDelayRisk(String delayRisk) {
        this.delayRisk = delayRisk;
    }

    public double getOnTimeProbability() {
        return onTimeProbability;
    }

    public void setOnTimeProbability(double onTimeProbability) {
        this.onTimeProbability = onTimeProbability;
    }

    public String getExplanation() {
        return explanation;
    }

    public void setExplanation(String explanation) {
        this.explanation = explanation;
    }
}
