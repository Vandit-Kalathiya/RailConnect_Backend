package com.railconnect.simulation_service.passenger.display;

import java.time.Instant;
import java.util.UUID;

public record StationBoardItem(
        UUID trainOperationId,
        String trainNumber,
        String trainName,
        String stationCode,
        String originStation,
        String destinationStation,
        Instant scheduledTime,
        Instant estimatedTime,
        int delayMinutes,
        String platformNumber,
        String status, // "ON_TIME", "DELAYED", "ARRIVED", "BOARDING", "DEPARTED", "CANCELLED"
        boolean isDeparture
) {}
