package com.railconnect.train_catalog_service.dto;

import java.util.List;

public class ConfirmSeatResponse {
    private String pnr;
    private String trainId;
    private String travelClass;
    private String status; // "CONFIRMED", "RAC", "WAITLIST"
    private List<String> confirmedSeats;
    private int waitlistPosition;

    public ConfirmSeatResponse() {}

    public ConfirmSeatResponse(String pnr, String trainId, String travelClass, String status, List<String> confirmedSeats, int waitlistPosition) {
        this.pnr = pnr;
        this.trainId = trainId;
        this.travelClass = travelClass;
        this.status = status;
        this.confirmedSeats = confirmedSeats;
        this.waitlistPosition = waitlistPosition;
    }

    public String getPnr() {
        return pnr;
    }

    public void setPnr(String pnr) {
        this.pnr = pnr;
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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public List<String> getConfirmedSeats() {
        return confirmedSeats;
    }

    public void setConfirmedSeats(List<String> confirmedSeats) {
        this.confirmedSeats = confirmedSeats;
    }

    public int getWaitlistPosition() {
        return waitlistPosition;
    }

    public void setWaitlistPosition(int waitlistPosition) {
        this.waitlistPosition = waitlistPosition;
    }
}
