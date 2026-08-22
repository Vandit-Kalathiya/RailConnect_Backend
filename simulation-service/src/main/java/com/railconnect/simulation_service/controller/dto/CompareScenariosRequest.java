package com.railconnect.simulation_service.controller.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CompareScenariosRequest(
        @NotNull(message = "Baseline simulation ID is required")
        UUID baselineSimulationId,
        @NotNull(message = "Comparison simulation ID is required")
        UUID comparisonSimulationId
) {}
