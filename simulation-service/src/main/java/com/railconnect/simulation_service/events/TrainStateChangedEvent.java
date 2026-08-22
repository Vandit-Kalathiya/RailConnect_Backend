package com.railconnect.simulation_service.events;

import com.railconnect.simulation_service.domain.train.TrainLifecycleState;

import java.time.Instant;
import java.util.UUID;

public record TrainStateChangedEvent(
        UUID trainOperationId,
        String trainNumber,
        TrainLifecycleState state,
        UUID currentStationId,
        UUID nextStationId,
        UUID currentSectionId,
        UUID currentPlatformId,
        double speedKmh,
        int delayMinutes,
        double latitude,
        double longitude,
        Instant timestamp
) {}
