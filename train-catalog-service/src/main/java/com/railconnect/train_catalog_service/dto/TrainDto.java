package com.railconnect.train_catalog_service.dto;

import java.util.List;

public class TrainDto {
    private String id;
    private String trainNumber;
    private String trainName;
    private String trainType;
    private String sourceStationCode;
    private String destinationStationCode;
    private String runsOnDays;
    private boolean active;
    private List<ScheduleDto> schedules;

    public TrainDto() {}

    public TrainDto(String id, String trainNumber, String trainName, String trainType, String sourceStationCode, String destinationStationCode, String runsOnDays, boolean active, List<ScheduleDto> schedules) {
        this.id = id;
        this.trainNumber = trainNumber;
        this.trainName = trainName;
        this.trainType = trainType;
        this.sourceStationCode = sourceStationCode;
        this.destinationStationCode = destinationStationCode;
        this.runsOnDays = runsOnDays;
        this.active = active;
        this.schedules = schedules;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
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

    public String getSourceStationCode() {
        return sourceStationCode;
    }

    public void setSourceStationCode(String sourceStationCode) {
        this.sourceStationCode = sourceStationCode;
    }

    public String getDestinationStationCode() {
        return destinationStationCode;
    }

    public void setDestinationStationCode(String destinationStationCode) {
        this.destinationStationCode = destinationStationCode;
    }

    public String getRunsOnDays() {
        return runsOnDays;
    }

    public void setRunsOnDays(String runsOnDays) {
        this.runsOnDays = runsOnDays;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public List<ScheduleDto> getSchedules() {
        return schedules;
    }

    public void setSchedules(List<ScheduleDto> schedules) {
        this.schedules = schedules;
    }
}
