package com.railconnect.simulation_service.dispatch.actions;

import java.util.UUID;

public record InjectDelayCommand(
        UUID targetOperationId,
        int delayMinutes,
        String cause,
        String actor
) implements Command {}
