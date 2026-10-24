package com.railconnect.simulation_service.controller.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

import java.util.List;

@Builder
public record DeployAdhocTrainRequest(
        @NotBlank(message = "Train number is required")
        String trainNumber,
        @NotBlank(message = "Train name is required")
        String trainName,
        String trainType,
        @NotBlank(message = "Source station code is required")
        String sourceStationCode,
        @NotBlank(message = "Destination station code is required")
        String destinationStationCode,
        Integer priority,
        String departureTime, // e.g. "14:30"
        List<AdhocStopDto> intermediateStops
) {
    public record AdhocStopDto(
            String stationCode,
            String arrivalTime,
            String departureTime,
            int distanceKm,
            String platformNumber
    ) {}
}
