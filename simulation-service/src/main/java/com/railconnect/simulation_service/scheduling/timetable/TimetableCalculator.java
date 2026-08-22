package com.railconnect.simulation_service.scheduling.timetable;

import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.scheduling.generator.Leg;
import com.railconnect.simulation_service.scheduling.generator.Route;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
public class TimetableCalculator {

    private static final int DEFAULT_OPERATIONAL_BUFFER_SECONDS = 120; // 2 min buffer

    public Timetable calculate(UUID trainOperationId, Route route, LocalDate journeyDate) {
        return calculate(trainOperationId, route, journeyDate, DEFAULT_OPERATIONAL_BUFFER_SECONDS);
    }

    public Timetable calculate(UUID trainOperationId, Route route, LocalDate journeyDate, int operationalBufferSeconds) {
        if (route == null || route.legs().isEmpty()) {
            throw new IllegalArgumentException("Route legs must not be empty");
        }

        double avgSpeed = 80.0;
        int typicalHaltSeconds = 180;

        List<ScheduleStop> stops = new ArrayList<>();
        Instant baseTime = journeyDate.atTime(route.baseDepartureTime()).toInstant(ZoneOffset.UTC);

        int seq = 1;
        Instant currentDeparture = baseTime;
        int totalDistance = 0;

        // Source Station stop
        stops.add(ScheduleStop.builder()
                .id(UUID.randomUUID())
                .trainOperationId(trainOperationId)
                .stationCode(route.sourceStationCode())
                .stationName(route.sourceStationCode())
                .platformNumber("1")
                .stopSequence(seq++)
                .scheduledArrival(currentDeparture)
                .scheduledDeparture(currentDeparture)
                .dwellDurationSeconds(0)
                .distanceKm(0)
                .dayNumber(1)
                .isSource(true)
                .isDestination(false)
                .build());

        // Intermediate and Terminus stops
        for (Leg leg : route.legs()) {
            Duration travelDuration = travelTime(leg.distanceKm(), avgSpeed, leg.maxSpeedKmh());
            Instant arrival = currentDeparture.plus(travelDuration);

            Duration dwell = leg.isTerminus() ? Duration.ZERO : Duration.ofSeconds(typicalHaltSeconds);
            Instant departure = arrival.plus(dwell);
            totalDistance += (int) leg.distanceKm();

            stops.add(ScheduleStop.builder()
                    .id(UUID.randomUUID())
                    .trainOperationId(trainOperationId)
                    .stationCode(leg.toStationCode())
                    .stationName(leg.toStationCode())
                    .platformNumber("1")
                    .stopSequence(seq++)
                    .scheduledArrival(arrival)
                    .scheduledDeparture(departure)
                    .dwellDurationSeconds((int) dwell.toSeconds())
                    .distanceKm(totalDistance)
                    .dayNumber(1)
                    .isSource(false)
                    .isDestination(leg.isTerminus())
                    .build());

            currentDeparture = departure.plus(Duration.ofSeconds(operationalBufferSeconds));
        }

        return new Timetable(stops);
    }

    private Duration travelTime(double distanceKm, double avgSpeedKmh, double sectionMaxSpeedKmh) {
        double effectiveSpeed = Math.min(avgSpeedKmh, sectionMaxSpeedKmh);
        if (effectiveSpeed <= 0) {
            effectiveSpeed = 60.0;
        }
        long minutes = Math.round((distanceKm / effectiveSpeed) * 60.0);
        return Duration.ofMinutes(Math.max(1, minutes));
    }
}
