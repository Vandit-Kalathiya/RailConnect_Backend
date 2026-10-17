package com.railconnect.train_catalog_service.dto;

import java.time.LocalDate;
import java.util.List;

public class TrainSearchResponse {
    private String trainId;
    private String trainNumber;
    private String trainName;
    private String trainType;
    private String originStationCode;
    private String destinationStationCode;
    private String departureTime;
    private String arrivalTime;
    private int durationMinutes;
    private LocalDate travelDate;
    private List<AvailabilityResponse> classAvailabilities;
    private boolean departed;
    private boolean bookable = true;
    private String departureStatus = "ON_TIME";
    private Long minutesUntilDeparture;

    public TrainSearchResponse() {}

    public TrainSearchResponse(String trainId, String trainNumber, String trainName, String trainType, String originStationCode, String destinationStationCode, String departureTime, String arrivalTime, int durationMinutes, LocalDate travelDate, List<AvailabilityResponse> classAvailabilities) {
        this(trainId, trainNumber, trainName, trainType, originStationCode, destinationStationCode, departureTime, arrivalTime, durationMinutes, travelDate, classAvailabilities, false, true, "ON_TIME", null);
    }

    public TrainSearchResponse(String trainId, String trainNumber, String trainName, String trainType, String originStationCode, String destinationStationCode, String departureTime, String arrivalTime, int durationMinutes, LocalDate travelDate, List<AvailabilityResponse> classAvailabilities, boolean departed, boolean bookable, String departureStatus, Long minutesUntilDeparture) {
        this.trainId = trainId;
        this.trainNumber = trainNumber;
        this.trainName = trainName;
        this.trainType = trainType;
        this.originStationCode = originStationCode;
        this.destinationStationCode = destinationStationCode;
        this.departureTime = departureTime;
        this.arrivalTime = arrivalTime;
        this.durationMinutes = durationMinutes;
        this.travelDate = travelDate;
        this.classAvailabilities = classAvailabilities;
        this.departed = departed;
        this.bookable = bookable;
        this.departureStatus = departureStatus;
        this.minutesUntilDeparture = minutesUntilDeparture;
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

    public String getTrainName() {
        return trainName;
    }

    public void setTrainName(String trainName) {
        this.trainName = trainName;
    }

    public String getTrainType() {
        return trainType;
    }

    public void setTrainType(String trainType) {
        this.trainType = trainType;
    }

    public String getOriginStationCode() {
        return originStationCode;
    }

    public void setOriginStationCode(String originStationCode) {
        this.originStationCode = originStationCode;
    }

    public String getDestinationStationCode() {
        return destinationStationCode;
    }

    public void setDestinationStationCode(String destinationStationCode) {
        this.destinationStationCode = destinationStationCode;
    }

    public String getDepartureTime() {
        return departureTime;
    }

    public void setDepartureTime(String departureTime) {
        this.departureTime = departureTime;
    }

    public String getArrivalTime() {
        return arrivalTime;
    }

    public void setArrivalTime(String arrivalTime) {
        this.arrivalTime = arrivalTime;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public void setDurationMinutes(int durationMinutes) {
        this.durationMinutes = durationMinutes;
    }

    public LocalDate getTravelDate() {
        return travelDate;
    }

    public void setTravelDate(LocalDate travelDate) {
        this.travelDate = travelDate;
    }

    public List<AvailabilityResponse> getClassAvailabilities() {
        return classAvailabilities;
    }

    public void setClassAvailabilities(List<AvailabilityResponse> classAvailabilities) {
        this.classAvailabilities = classAvailabilities;
    }

    public boolean isDeparted() {
        return departed;
    }

    public void setDeparted(boolean departed) {
        this.departed = departed;
    }

    public boolean isBookable() {
        return bookable;
    }

    public void setBookable(boolean bookable) {
        this.bookable = bookable;
    }

    public String getDepartureStatus() {
        return departureStatus;
    }

    public void setDepartureStatus(String departureStatus) {
        this.departureStatus = departureStatus;
    }

    public Long getMinutesUntilDeparture() {
        return minutesUntilDeparture;
    }

    public void setMinutesUntilDeparture(Long minutesUntilDeparture) {
        this.minutesUntilDeparture = minutesUntilDeparture;
    }
}
