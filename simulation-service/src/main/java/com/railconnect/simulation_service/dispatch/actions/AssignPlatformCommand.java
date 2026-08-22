package com.railconnect.simulation_service.dispatch.actions;

import java.util.UUID;

public record AssignPlatformCommand(
        UUID targetOperationId,
        UUID platformId,
        String reason,
        String actor
) implements Command {}
