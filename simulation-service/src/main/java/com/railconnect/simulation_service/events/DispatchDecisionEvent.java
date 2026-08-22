package com.railconnect.simulation_service.events;

import com.railconnect.simulation_service.dispatch.DispatchActionType;

import java.time.Instant;
import java.util.UUID;

public record DispatchDecisionEvent(
        UUID decisionId,
        UUID simulationId,
        UUID trainOperationId,
        DispatchActionType actionType,
        Integer holdDurationSeconds,
        UUID assignedPlatformId,
        Integer newPriority,
        String rationale,
        String actor,
        Instant timestamp
) {}
