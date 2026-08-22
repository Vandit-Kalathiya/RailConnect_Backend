package com.railconnect.simulation_service.controller.dto;

import com.railconnect.simulation_service.scheduling.conflict.ConflictType;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record EvaluateAutopilotRequest(
        @NotNull(message = "Train A ID is required")
        UUID trainAId,
        UUID trainBId,
        ConflictType conflictType,
        String description,
        int delayMinutes
) {}
