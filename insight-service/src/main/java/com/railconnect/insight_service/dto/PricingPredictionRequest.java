package com.railconnect.insight_service.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public class PricingPredictionRequest {
    private String trainId;
    private String trainNumber;
    private String origin;
    private String destination;
    private LocalDate travelDate;
    private String travelClass;
    private BigDecimal baseFare;

    public PricingPredictionRequest() {}

    public PricingPredictionRequest(String trainId, String trainNumber, String origin, String destination, LocalDate travelDate, String travelClass, BigDecimal baseFare) {
        this.trainId = trainId;
        this.trainNumber = trainNumber;
        this.origin = origin;
        this.destination = destination;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.baseFare = baseFare;
    }

    public String getTrainId() {
        return trainId;
    }

    public void setTrainId(String trainId) {
        this.trainId = trainId;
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

    public LocalDate getTravelDate() {
        return travelDate;
    }

    public void setTravelDate(LocalDate travelDate) {
        this.travelDate = travelDate;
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
}
