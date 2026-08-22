package com.railconnect.simulation_service.scheduling.conflict;

import com.railconnect.simulation_service.client.dto.TrainCatalogDto;

import java.time.Instant;
import java.util.UUID;

public record Conflict(
        String conflictId,
        ConflictType type,
        String description,
        UUID affectedResourceId,
        Instant startTime,
        Instant endTime,
        TrainCatalogDto trainA,
        TrainCatalogDto trainB,
        int severity
) {
    public static Conflict of(ConflictType type, String description, UUID resourceId, Instant start, Instant end, TrainCatalogDto a, TrainCatalogDto b) {
        return new Conflict(UUID.randomUUID().toString(), type, description, resourceId, start, end, a, b, 2);
    }
}
