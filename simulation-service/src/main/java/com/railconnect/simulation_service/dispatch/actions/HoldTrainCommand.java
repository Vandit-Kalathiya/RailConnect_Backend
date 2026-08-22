package com.railconnect.simulation_service.dispatch.actions;

import java.time.Duration;
import java.util.UUID;

public record HoldTrainCommand(
        UUID targetOperationId,
        Duration holdDuration,
        String reason,
        String actor
) implements Command {}
