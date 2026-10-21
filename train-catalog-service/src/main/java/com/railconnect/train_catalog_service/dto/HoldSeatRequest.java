package com.railconnect.train_catalog_service.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HoldSeatRequest {

    @NotBlank(message = "Train ID is required")
    private String trainId;

    @NotNull(message = "Travel date is required")
    private LocalDate travelDate;

    @NotBlank(message = "Travel class is required (1A, 2A, 3A, SL, CC, 2S)")
    private String travelClass;

    @Min(value = 1, message = "Passenger count must be at least 1")
    private int passengerCount;

    @NotBlank(message = "User ID is required")
    private String userId;

    private List<String> berthPreferences;
}
