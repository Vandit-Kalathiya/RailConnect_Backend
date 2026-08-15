package com.railconnect.train_catalog_service.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public class HoldSeatResponse {
    private String holdReference;
    private String trainId;
    private LocalDate travelDate;
    private String travelClass;
    private String allocationType; // "CONFIRMED", "RAC", "WAITLIST"
    private List<String> allocatedSeats;
    private int waitlistPosition;
    private Instant expiresAt;
    private long holdDurationSeconds;

    public HoldSeatResponse() {}

    public HoldSeatResponse(String holdReference, String trainId, LocalDate travelDate, String travelClass, String allocationType, List<String> allocatedSeats, int waitlistPosition, Instant expiresAt, long holdDurationSeconds) {
        this.holdReference = holdReference;
        this.trainId = trainId;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.allocationType = allocationType;
        this.allocatedSeats = allocatedSeats;
        this.waitlistPosition = waitlistPosition;
        this.expiresAt = expiresAt;
        this.holdDurationSeconds = holdDurationSeconds;
    }

    public String getHoldReference() {
        return holdReference;
    }

    public void setHoldReference(String holdReference) {
        this.holdReference = holdReference;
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

    public String getAllocationType() {
        return allocationType;
    }

    public void setAllocationType(String allocationType) {
        this.allocationType = allocationType;
    }

    public List<String> getAllocatedSeats() {
        return allocatedSeats;
    }

    public void setAllocatedSeats(List<String> allocatedSeats) {
        this.allocatedSeats = allocatedSeats;
    }

    public int getWaitlistPosition() {
        return waitlistPosition;
    }

    public void setWaitlistPosition(int waitlistPosition) {
        this.waitlistPosition = waitlistPosition;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public long getHoldDurationSeconds() {
        return holdDurationSeconds;
    }

    public void setHoldDurationSeconds(long holdDurationSeconds) {
        this.holdDurationSeconds = holdDurationSeconds;
    }
}
