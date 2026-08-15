package com.railconnect.train_catalog_service.dto;

public class ScheduleDto {
    private String id;
    private String stationCode;
    private int stopNumber;
    private String arrivalTime;
    private String departureTime;
    private int distanceKm;
    private int dayNumber;

    public ScheduleDto() {}

    public ScheduleDto(String id, String stationCode, int stopNumber, String arrivalTime, String departureTime, int distanceKm, int dayNumber) {
        this.id = id;
        this.stationCode = stationCode;
        this.stopNumber = stopNumber;
        this.arrivalTime = arrivalTime;
        this.departureTime = departureTime;
        this.distanceKm = distanceKm;
        this.dayNumber = dayNumber;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getStationCode() {
        return stationCode;
    }

    public void setStationCode(String stationCode) {
        this.stationCode = stationCode;
    }

    public int getStopNumber() {
        return stopNumber;
    }

    public void setStopNumber(int stopNumber) {
        this.stopNumber = stopNumber;
    }

    public String getArrivalTime() {
        return arrivalTime;
    }

    public void setArrivalTime(String arrivalTime) {
        this.arrivalTime = arrivalTime;
    }

    public String getDepartureTime() {
        return departureTime;
    }

    public void setDepartureTime(String departureTime) {
        this.departureTime = departureTime;
    }

    public int getDistanceKm() {
        return distanceKm;
    }

    public void setDistanceKm(int distanceKm) {
        this.distanceKm = distanceKm;
    }

    public int getDayNumber() {
        return dayNumber;
    }

    public void setDayNumber(int dayNumber) {
        this.dayNumber = dayNumber;
    }
}
