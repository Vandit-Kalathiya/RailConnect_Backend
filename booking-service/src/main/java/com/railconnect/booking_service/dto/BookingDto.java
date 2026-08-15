package com.railconnect.booking_service.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public class BookingDto {
    private String id;
    private String pnr;
    private String userId;
    private String trainId;
    private String trainNumber;
    private String trainName;
    private String originStationCode;
    private String destinationStationCode;
    private LocalDate travelDate;
    private String travelClass;
    private String quota;
    private BigDecimal totalFare;
    private String status;
    private String holdReference;
    private List<BookingPassengerDto> passengers;
    private Instant createdAt;
    private Instant updatedAt;

    public BookingDto() {}

    public BookingDto(String id, String pnr, String userId, String trainId, String trainNumber, String trainName, String originStationCode, String destinationStationCode, LocalDate travelDate, String travelClass, String quota, BigDecimal totalFare, String status, String holdReference, List<BookingPassengerDto> passengers, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.pnr = pnr;
        this.userId = userId;
        this.trainId = trainId;
        this.trainNumber = trainNumber;
        this.trainName = trainName;
        this.originStationCode = originStationCode;
        this.destinationStationCode = destinationStationCode;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.quota = quota;
        this.totalFare = totalFare;
        this.status = status;
        this.holdReference = holdReference;
        this.passengers = passengers;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getPnr() {
        return pnr;
    }

    public void setPnr(String pnr) {
        this.pnr = pnr;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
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

    public String getQuota() {
        return quota;
    }

    public void setQuota(String quota) {
        this.quota = quota;
    }

    public BigDecimal getTotalFare() {
        return totalFare;
    }

    public void setTotalFare(BigDecimal totalFare) {
        this.totalFare = totalFare;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getHoldReference() {
        return holdReference;
    }

    public void setHoldReference(String holdReference) {
        this.holdReference = holdReference;
    }

    public List<BookingPassengerDto> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<BookingPassengerDto> passengers) {
        this.passengers = passengers;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
