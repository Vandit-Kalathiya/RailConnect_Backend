package com.railconnect.simulation_service.passenger.display;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record StationDisplayBoard(
        UUID stationId,
        String stationCode,
        String stationName,
        Instant currentTime,
        List<StationBoardItem> arrivals,
        List<StationBoardItem> departures
) {}
