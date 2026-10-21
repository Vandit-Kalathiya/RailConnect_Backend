package com.railconnect.booking_service.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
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

    @Builder.Default
    private String quota = "GENERAL";

    @NotNull(message = "Total fare is required")
    private BigDecimal totalFare;

    @NotEmpty(message = "At least one passenger is required")
    @Size(max = 6, message = "Maximum 6 passengers allowed per standard booking (4 for Tatkal)")
    @Valid
    private List<CreateBookingPassengerRequest> passengers;

    public CreateBookingRequest(String trainId, String trainNumber, String trainName, String originStationCode, String destinationStationCode, LocalDate travelDate, String travelClass, String quota, BigDecimal totalFare, List<CreateBookingPassengerRequest> passengers) {
        this(trainId, trainNumber, trainName, originStationCode, destinationStationCode, travelDate, null, travelClass, quota, totalFare, passengers);
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateBookingPassengerRequest {
        private String fullName;
        private int age;
        private String gender;
        private String berthPreference;
    }
}
