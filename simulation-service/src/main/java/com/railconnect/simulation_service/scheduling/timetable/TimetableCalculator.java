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

    public Timetable calculateFromCatalogSchedules(UUID trainOperationId, List<com.railconnect.simulation_service.client.dto.ScheduleCatalogDto> schedules, LocalDate journeyDate) {
        if (schedules == null || schedules.isEmpty()) {
            throw new IllegalArgumentException("Catalog schedules must not be empty");
        }

        List<ScheduleStop> stops = new ArrayList<>();
        int seq = 1;
        int n = schedules.size();

        for (int i = 0; i < n; i++) {
            com.railconnect.simulation_service.client.dto.ScheduleCatalogDto s = schedules.get(i);
            boolean isSource = (i == 0);
            boolean isDest = (i == n - 1);
            int dayOffset = Math.max(0, s.getDayNumber() - 1);
            LocalDate stopDate = journeyDate.plusDays(dayOffset);

            java.time.LocalTime arrTime = parseTimeSafe(s.getArrivalTime());
            java.time.LocalTime depTime = parseTimeSafe(s.getDepartureTime());

            Instant scheduledArrival;
            Instant scheduledDeparture;

            if (isSource) {
                if (depTime == null) depTime = java.time.LocalTime.of(6, 0);
                scheduledDeparture = stopDate.atTime(depTime).toInstant(ZoneOffset.UTC);
                scheduledArrival = scheduledDeparture;
            } else if (isDest) {
                if (arrTime == null) arrTime = (depTime != null ? depTime : java.time.LocalTime.of(12, 0));
                scheduledArrival = stopDate.atTime(arrTime).toInstant(ZoneOffset.UTC);
                scheduledDeparture = scheduledArrival;
            } else {
                if (arrTime == null && depTime != null) arrTime = depTime.minusMinutes(2);
                if (depTime == null && arrTime != null) depTime = arrTime.plusMinutes(2);
                if (arrTime == null) arrTime = java.time.LocalTime.of(8, 0);
                if (depTime == null) depTime = arrTime.plusMinutes(2);

                scheduledArrival = stopDate.atTime(arrTime).toInstant(ZoneOffset.UTC);
                scheduledDeparture = stopDate.atTime(depTime).toInstant(ZoneOffset.UTC);
            }

            int dwellSec = (int) Math.max(0, Duration.between(scheduledArrival, scheduledDeparture).toSeconds());

            stops.add(ScheduleStop.builder()
                    .id(UUID.randomUUID())
                    .trainOperationId(trainOperationId)
                    .stationCode(s.getStationCode())
                    .stationName(s.getStationCode())
                    .platformNumber("1")
                    .stopSequence(seq++)
                    .scheduledArrival(scheduledArrival)
                    .scheduledDeparture(scheduledDeparture)
                    .dwellDurationSeconds(dwellSec)
                    .distanceKm(s.getDistanceKm())
                    .dayNumber(s.getDayNumber() > 0 ? s.getDayNumber() : 1)
                    .isSource(isSource)
                    .isDestination(isDest)
                    .build());
        }

        return new Timetable(stops);
    }

    private java.time.LocalTime parseTimeSafe(String timeStr) {
        if (timeStr == null || timeStr.isBlank()) return null;
        try {
            String clean = timeStr.trim();
            if (clean.length() >= 5) {
                return java.time.LocalTime.parse(clean.substring(0, 5));
            }
            return java.time.LocalTime.parse(clean);
        } catch (Exception e) {
            return null;
        }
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
