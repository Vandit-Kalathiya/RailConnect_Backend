package com.railconnect.simulation_service.dispatch.actions;

import java.util.UUID;

public sealed interface Command permits
        HoldTrainCommand,
        ReleaseTrainCommand,
        AssignPlatformCommand,
        ChangePriorityCommand,
        InjectDelayCommand,
        ResolveConflictCommand {

    UUID targetOperationId();
    String actor();
}
