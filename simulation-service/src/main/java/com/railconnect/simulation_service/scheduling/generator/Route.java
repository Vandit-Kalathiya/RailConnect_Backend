package com.railconnect.simulation_service.scheduling.generator;

import java.time.LocalTime;
import java.util.List;

public record Route(
        String sourceStationCode,
        String destinationStationCode,
        LocalTime baseDepartureTime,
        List<Leg> legs
) {
    public double totalDistanceKm() {
        if (legs == null) return 0.0;
        return legs.stream().mapToDouble(Leg::distanceKm).sum();
    }
}
