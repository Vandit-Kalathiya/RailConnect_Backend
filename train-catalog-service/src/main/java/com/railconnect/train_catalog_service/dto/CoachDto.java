package com.railconnect.train_catalog_service.dto;

public class CoachDto {
    private String id;
    private String trainId;
    private String coachNumber;
    private String travelClass;
    private int totalSeats;

    public CoachDto() {}

    public CoachDto(String id, String trainId, String coachNumber, String travelClass, int totalSeats) {
        this.id = id;
        this.trainId = trainId;
        this.coachNumber = coachNumber;
        this.travelClass = travelClass;
        this.totalSeats = totalSeats;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTrainId() {
        return trainId;
    }

    public void setTrainId(String trainId) {
        this.trainId = trainId;
    }

    public String getCoachNumber() {
        return coachNumber;
    }

    public void setCoachNumber(String coachNumber) {
        this.coachNumber = coachNumber;
    }

    public String getTravelClass() {
        return travelClass;
    }

    public void setTravelClass(String travelClass) {
        this.travelClass = travelClass;
    }

    public int getTotalSeats() {
        return totalSeats;
    }

    public void setTotalSeats(int totalSeats) {
        this.totalSeats = totalSeats;
    }
}
