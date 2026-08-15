package com.railconnect.train_catalog_service.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

public class ConfirmSeatRequest {

    @NotBlank(message = "Hold reference is required")
    private String holdReference;

    @NotBlank(message = "PNR is required")
    private String pnr;

    private List<PassengerInfo> passengers;

    public ConfirmSeatRequest() {}

    public ConfirmSeatRequest(String holdReference, String pnr, List<PassengerInfo> passengers) {
        this.holdReference = holdReference;
        this.pnr = pnr;
        this.passengers = passengers;
    }

    public String getHoldReference() {
        return holdReference;
    }

    public void setHoldReference(String holdReference) {
        this.holdReference = holdReference;
    }

    public String getPnr() {
        return pnr;
    }

    public void setPnr(String pnr) {
        this.pnr = pnr;
    }

    public List<PassengerInfo> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<PassengerInfo> passengers) {
        this.passengers = passengers;
    }

    public static class PassengerInfo {
        private String passengerId;
        private String passengerName;

        public PassengerInfo() {}

        public PassengerInfo(String passengerId, String passengerName) {
            this.passengerId = passengerId;
            this.passengerName = passengerName;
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
    }
}
