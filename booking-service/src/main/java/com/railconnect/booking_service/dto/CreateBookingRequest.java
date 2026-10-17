package com.railconnect.booking_service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class CreateBookingRequest {

    @NotNull(message = "Train ID is required")
    private String trainId;

    @NotNull(message = "Train number is required")
    private String trainNumber;

    @NotNull(message = "Train name is required")
    private String trainName;

    @NotNull(message = "Origin station code is required")
    private String originStationCode;

    @NotNull(message = "Destination station code is required")
    private String destinationStationCode;

    @NotNull(message = "Travel date is required")
    private LocalDate travelDate;

    private String departureTime;

    @NotNull(message = "Travel class is required")
    private String travelClass;

    private String quota = "GENERAL";

    @NotNull(message = "Total fare is required")
    private BigDecimal totalFare;

    @NotEmpty(message = "At least one passenger is required")
    @Size(max = 6, message = "Maximum 6 passengers allowed per standard booking (4 for Tatkal)")
    @Valid
    private List<CreateBookingPassengerRequest> passengers;

    public CreateBookingRequest() {}

    public CreateBookingRequest(String trainId, String trainNumber, String trainName, String originStationCode, String destinationStationCode, LocalDate travelDate, String travelClass, String quota, BigDecimal totalFare, List<CreateBookingPassengerRequest> passengers) {
        this(trainId, trainNumber, trainName, originStationCode, destinationStationCode, travelDate, null, travelClass, quota, totalFare, passengers);
    }

    public CreateBookingRequest(String trainId, String trainNumber, String trainName, String originStationCode, String destinationStationCode, LocalDate travelDate, String departureTime, String travelClass, String quota, BigDecimal totalFare, List<CreateBookingPassengerRequest> passengers) {
        this.trainId = trainId;
        this.trainNumber = trainNumber;
        this.trainName = trainName;
        this.originStationCode = originStationCode;
        this.destinationStationCode = destinationStationCode;
        this.travelDate = travelDate;
        this.departureTime = departureTime;
        this.travelClass = travelClass;
        this.quota = quota != null ? quota : "GENERAL";
        this.totalFare = totalFare;
        this.passengers = passengers;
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

    public String getDepartureTime() {
        return departureTime;
    }

    public void setDepartureTime(String departureTime) {
        this.departureTime = departureTime;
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

    public List<CreateBookingPassengerRequest> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<CreateBookingPassengerRequest> passengers) {
        this.passengers = passengers;
    }

    public static class CreateBookingPassengerRequest {
        private String fullName;
        private int age;
        private String gender;
        private String berthPreference;

        public CreateBookingPassengerRequest() {}

        public CreateBookingPassengerRequest(String fullName, int age, String gender, String berthPreference) {
            this.fullName = fullName;
            this.age = age;
            this.gender = gender;
            this.berthPreference = berthPreference;
        }

        public String getFullName() {
            return fullName;
        }

        public void setFullName(String fullName) {
            this.fullName = fullName;
        }

        public int getAge() {
            return age;
        }

        public void setAge(int age) {
            this.age = age;
        }

        public String getGender() {
            return gender;
        }

        public void setGender(String gender) {
            this.gender = gender;
        }

        public String getBerthPreference() {
            return berthPreference;
        }

        public void setBerthPreference(String berthPreference) {
            this.berthPreference = berthPreference;
        }
    }
}
