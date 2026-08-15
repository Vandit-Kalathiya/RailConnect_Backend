package com.railconnect.train_catalog_service.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

public class HoldSeatRequest {

    @NotBlank(message = "Train ID is required")
    private String trainId;

    @NotNull(message = "Travel date is required")
    private LocalDate travelDate;

    @NotBlank(message = "Travel class is required (1A, 2A, 3A, SL, CC, 2S)")
    private String travelClass;

    @Min(value = 1, message = "Passenger count must be at least 1")
    private int passengerCount;

    @NotBlank(message = "User ID is required")
    private String userId;

    private List<String> berthPreferences;

    public HoldSeatRequest() {}

    public HoldSeatRequest(String trainId, LocalDate travelDate, String travelClass, int passengerCount, String userId, List<String> berthPreferences) {
        this.trainId = trainId;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.passengerCount = passengerCount;
        this.userId = userId;
        this.berthPreferences = berthPreferences;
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

    public int getPassengerCount() {
        return passengerCount;
    }

    public void setPassengerCount(int passengerCount) {
        this.passengerCount = passengerCount;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public List<String> getBerthPreferences() {
        return berthPreferences;
    }

    public void setBerthPreferences(List<String> berthPreferences) {
        this.berthPreferences = berthPreferences;
    }
}
