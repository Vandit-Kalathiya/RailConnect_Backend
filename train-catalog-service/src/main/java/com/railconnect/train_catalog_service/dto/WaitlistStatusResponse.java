package com.railconnect.train_catalog_service.dto;

import java.time.LocalDate;
import java.util.List;

public class WaitlistStatusResponse {
    private String pnr;
    private String trainId;
    private LocalDate travelDate;
    private String travelClass;
    private List<PassengerWaitlistStatus> passengers;

    public WaitlistStatusResponse() {}

    public WaitlistStatusResponse(String pnr, String trainId, LocalDate travelDate, String travelClass, List<PassengerWaitlistStatus> passengers) {
        this.pnr = pnr;
        this.trainId = trainId;
        this.travelDate = travelDate;
        this.travelClass = travelClass;
        this.passengers = passengers;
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

    public List<PassengerWaitlistStatus> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<PassengerWaitlistStatus> passengers) {
        this.passengers = passengers;
    }

    public static class PassengerWaitlistStatus {
        private String passengerId;
        private String passengerName;
        private String entryType;
        private int currentPosition;
        private String status;

        public PassengerWaitlistStatus() {}

        public PassengerWaitlistStatus(String passengerId, String passengerName, String entryType, int currentPosition, String status) {
            this.passengerId = passengerId;
            this.passengerName = passengerName;
            this.entryType = entryType;
            this.currentPosition = currentPosition;
            this.status = status;
        }

        public String getPassengerId() {
            return passengerId;
        }

        public void setPassengerId(String passengerId) {
            this.passengerId = passengerId;
        }

        public String getPassengerName() {
            return passengerName;
        }

        public void setPassengerName(String passengerName) {
            this.passengerName = passengerName;
        }

        public String getEntryType() {
            return entryType;
        }

        public void setEntryType(String entryType) {
            this.entryType = entryType;
        }

        public int getCurrentPosition() {
            return currentPosition;
        }

        public void setCurrentPosition(int currentPosition) {
            this.currentPosition = currentPosition;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }
    }
}
