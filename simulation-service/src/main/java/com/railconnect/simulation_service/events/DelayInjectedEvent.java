package com.railconnect.simulation_service.events;

import com.railconnect.simulation_service.simulation.delay.DelayCause;
import com.railconnect.simulation_service.simulation.delay.DelaySeverity;

import java.time.Instant;
import java.util.UUID;

public record DelayInjectedEvent(
        UUID delayId,
        UUID simulationId,
        UUID trainOperationId,
        DelayCause cause,
        int delayMinutes,
        DelaySeverity severity,
        UUID parentDelayId,
        Instant timestamp
) {}
