package com.railconnect.simulation_service.scheduling.timetable;

import com.railconnect.simulation_service.domain.train.ScheduleStop;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public record Timetable(List<ScheduleStop> stops) {
    public Timetable {
        if (stops == null || stops.isEmpty()) {
            throw new IllegalArgumentException("Timetable stops must not be null or empty");
        }
        stops = Collections.unmodifiableList(stops);
    }

    public Instant departureTime() {
        return stops.get(0).getScheduledDeparture();
    }

    public Instant arrivalTime() {
        return stops.get(stops.size() - 1).getScheduledArrival();
    }

    public Duration totalTravelDuration() {
        if (departureTime() == null || arrivalTime() == null) {
            return Duration.ZERO;
        }
        return Duration.between(departureTime(), arrivalTime());
    }

    public Optional<ScheduleStop> findStopForStation(UUID stationId) {
        if (stationId == null) return Optional.empty();
        return stops.stream().filter(s -> stationId.equals(s.getStationId())).findFirst();
    }

    public ScheduleStop getFirstStop() {
        return stops.get(0);
    }

    public ScheduleStop getLastStop() {
        return stops.get(stops.size() - 1);
    }
}
