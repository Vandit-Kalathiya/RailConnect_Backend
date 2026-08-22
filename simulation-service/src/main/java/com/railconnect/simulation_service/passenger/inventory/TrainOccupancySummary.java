package com.railconnect.simulation_service.passenger.inventory;

import com.railconnect.simulation_service.domain.train.CoachType;

import java.util.Map;
import java.util.UUID;

public record TrainOccupancySummary(
        UUID trainOperationId,
        String trainNumber,
        int totalCapacity,
        int totalReserved,
        int totalAvailable,
        double overallOccupancyPercent,
        Map<CoachType, Integer> classWiseAvailable,
        Map<CoachType, Integer> classWiseReserved
) {}
