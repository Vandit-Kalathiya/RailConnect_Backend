package com.railconnect.simulation_service.controller.dto;

import com.railconnect.simulation_service.scheduling.generator.GenerationMode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record GenerateTrainsRequest(
        @Min(value = 1, message = "Horizon days must be at least 1")
        @Max(value = 120, message = "Horizon days cannot exceed 120")
        int horizonDays,
        GenerationMode mode,
        Long seed
) {}
