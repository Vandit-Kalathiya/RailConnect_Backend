package com.railconnect.simulation_service.passenger.notification;

import java.time.Instant;
import java.util.UUID;

public record PassengerAlert(
        UUID alertId,
        UUID trainOperationId,
        String trainNumber,
        UUID affectedStationId,
        String alertType, // "DELAY_ALERT", "PLATFORM_CHANGE", "ARRIVAL_IMMINENT", "CANCELLATION"
        String title,
        String message,
        Instant timestamp
) {}
