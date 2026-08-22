package com.railconnect.simulation_service.dispatch.actions;

import java.util.UUID;

public record ChangePriorityCommand(
        UUID targetOperationId,
        int newPriority,
        String reason,
        String actor
) implements Command {}
