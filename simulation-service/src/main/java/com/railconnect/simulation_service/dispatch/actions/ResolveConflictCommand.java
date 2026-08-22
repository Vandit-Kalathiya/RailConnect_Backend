package com.railconnect.simulation_service.dispatch.actions;

import java.util.UUID;

public record ResolveConflictCommand(
        UUID targetOperationId,
        String conflictId,
        String resolutionStrategy,
        String actor
) implements Command {}
