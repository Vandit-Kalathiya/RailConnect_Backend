package com.railconnect.train_catalog_service.dto;

import java.time.LocalDate;

public class AvailabilityResponse {
    private String trainId;
    private LocalDate travelDate;
    private String travelClass;
    private String status; // "AVAILABLE", "RAC", "WAITLIST", "REGRET"
    private int availableCount;
    private int racCount;
    private int waitlistCount;
    private int fare;
    private int baseFare;

    public AvailabilityResponse() {}

    public AvailabilityResponse(String trainId, LocalDate travelDate, String travelClass, String status, int availableCount, int racCount, int waitlistCount) {
        this(trainId, travelDate, travelClass, status, availableCount, racCount, waitlistCount, 0);
    }

    public AvailabilityResponse(String trainId, LocalDate travelDate, String travelClass, String status, int availableCount, int racCount, int waitlistCount, int fare) {
        this.trainId = trainId;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.status = status;
        this.availableCount = availableCount;
        this.racCount = racCount;
        this.waitlistCount = waitlistCount;
        this.fare = fare;
        this.baseFare = fare;
    }

    public String getTrainId() {
        return trainId;
    }

    public void setTrainId(String trainId) {
        this.trainId = trainId;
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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getAvailableCount() {
        return availableCount;
    }

    public void setAvailableCount(int availableCount) {
        this.availableCount = availableCount;
    }

    public int getRacCount() {
        return racCount;
    }

    public void setRacCount(int racCount) {
        this.racCount = racCount;
    }

    public int getWaitlistCount() {
        return waitlistCount;
    }

    public void setWaitlistCount(int waitlistCount) {
        this.waitlistCount = waitlistCount;
    }

    public int getFare() {
        return fare;
    }

    public void setFare(int fare) {
        this.fare = fare;
        if (this.baseFare == 0) {
            this.baseFare = fare;
        }
    }

    public int getBaseFare() {
        return baseFare;
    }

    public void setBaseFare(int baseFare) {
        this.baseFare = baseFare;
    }
}
