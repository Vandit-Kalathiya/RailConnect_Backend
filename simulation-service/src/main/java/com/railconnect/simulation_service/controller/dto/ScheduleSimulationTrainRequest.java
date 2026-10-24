package com.railconnect.simulation_service.controller.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

import java.time.LocalDate;

@Builder
public record ScheduleSimulationTrainRequest(
        @NotBlank(message = "Train number or ID is required")
        String trainNumber,
        LocalDate journeyDate,
        Integer priority,
        String departureTimeOverride,
        Boolean autoStartIfPast
) {}
