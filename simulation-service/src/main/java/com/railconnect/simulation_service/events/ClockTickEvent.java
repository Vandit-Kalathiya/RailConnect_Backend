package com.railconnect.simulation_service.events;

import com.railconnect.simulation_service.domain.simulation.ClockMode;

import java.time.Instant;
import java.util.UUID;

public record ClockTickEvent(
        UUID simulationId,
        Instant simulationTime,
        double speedFactor,
        ClockMode clockMode,
        long tickDurationNanos,
        long simulationLagMs,
        int activeTrainsCount,
        Instant timestamp
) {}
