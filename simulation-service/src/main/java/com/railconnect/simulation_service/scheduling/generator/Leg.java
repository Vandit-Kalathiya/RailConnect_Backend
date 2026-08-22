package com.railconnect.simulation_service.scheduling.generator;

public record Leg(
        String fromStationCode,
        String toStationCode,
        String trackSectionId,
        double distanceKm,
        double maxSpeedKmh,
        boolean isTerminus
) {}
