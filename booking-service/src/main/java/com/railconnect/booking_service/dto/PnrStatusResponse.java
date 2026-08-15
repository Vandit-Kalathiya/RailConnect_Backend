package com.railconnect.booking_service.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public class PnrStatusResponse {
    private String pnr;
    private String trainNumber;
    private String trainName;
    private String originStationCode;
    private String destinationStationCode;
    private LocalDate travelDate;
    private String travelClass;
    private String quota;
    private BigDecimal totalFare;
    private String bookingStatus;
    private List<BookingPassengerDto> passengers;
    private Instant bookedAt;

    public PnrStatusResponse() {}

    public PnrStatusResponse(String pnr, String trainNumber, String trainName, String originStationCode, String destinationStationCode, LocalDate travelDate, String travelClass, String quota, BigDecimal totalFare, String bookingStatus, List<BookingPassengerDto> passengers, Instant bookedAt) {
        this.pnr = pnr;
        this.trainNumber = trainNumber;
        this.trainName = trainName;
        this.originStationCode = originStationCode;
        this.destinationStationCode = destinationStationCode;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.quota = quota;
        this.totalFare = totalFare;
        this.bookingStatus = bookingStatus;
        this.passengers = passengers;
        this.bookedAt = bookedAt;
    }

    public String getPnr() {
        return pnr;
    }

    public void setPnr(String pnr) {
        this.pnr = pnr;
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

    public String getBookingStatus() {
        return bookingStatus;
    }

    public void setBookingStatus(String bookingStatus) {
        this.bookingStatus = bookingStatus;
    }

    public List<BookingPassengerDto> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<BookingPassengerDto> passengers) {
        this.passengers = passengers;
    }

    public Instant getBookedAt() {
        return bookedAt;
    }

    public void setBookedAt(Instant bookedAt) {
        this.bookedAt = bookedAt;
    }
}
