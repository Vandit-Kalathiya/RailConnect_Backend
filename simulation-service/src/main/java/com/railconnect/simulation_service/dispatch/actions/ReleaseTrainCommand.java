package com.railconnect.simulation_service.dispatch.actions;

import java.util.UUID;

public record ReleaseTrainCommand(
        UUID targetOperationId,
        String reason,
        String actor
) implements Command {}
