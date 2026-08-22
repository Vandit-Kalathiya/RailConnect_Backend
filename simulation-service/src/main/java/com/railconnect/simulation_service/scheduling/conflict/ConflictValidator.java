package com.railconnect.simulation_service.scheduling.conflict;

import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.infrastructure.persistence.repository.ScheduleStopRepository;
import com.railconnect.simulation_service.scheduling.generator.CandidateOperation;
import com.railconnect.simulation_service.scheduling.generator.Route;
import com.railconnect.simulation_service.scheduling.timetable.Timetable;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Component
public class ConflictValidator {

    private final ScheduleStopRepository scheduleStopRepository;

    public ConflictValidator(ScheduleStopRepository scheduleStopRepository) {
        this.scheduleStopRepository = scheduleStopRepository;
    }

    public List<Conflict> validate(CandidateOperation candidate, Timetable timetable, Route route) {
        if (candidate == null || timetable == null || route == null) {
            return Collections.emptyList();
        }

        List<Conflict> conflicts = new ArrayList<>();
        conflicts.addAll(checkPlatformOverlap(candidate.train(), timetable));
        conflicts.addAll(checkHeadway(candidate.train(), timetable, route));
        return conflicts;
    }

    private List<Conflict> checkPlatformOverlap(TrainCatalogDto train, Timetable timetable) {
        List<Conflict> conflicts = new ArrayList<>();
        for (ScheduleStop stop : timetable.stops()) {
            if (stop.getPlatformNumber() == null || stop.getScheduledArrival() == null || stop.getScheduledDeparture() == null) {
                continue;
            }
            List<ScheduleStop> existingStops = scheduleStopRepository.findByStationCode(stop.getStationCode());
            for (ScheduleStop existing : existingStops) {
                if (existing.getId().equals(stop.getId()) || !stop.getPlatformNumber().equals(existing.getPlatformNumber())) {
                    continue;
                }
                if (isIntervalOverlapping(stop.getScheduledArrival(), stop.getScheduledDeparture(),
                        existing.getScheduledArrival(), existing.getScheduledDeparture())) {
                    conflicts.add(Conflict.of(
                            ConflictType.PLATFORM_OVERLAP,
                            String.format("Platform %s contested at station %s", stop.getPlatformNumber(), stop.getStationCode()),
                            UUID.randomUUID(),
                            stop.getScheduledArrival(),
                            stop.getScheduledDeparture(),
                            train,
                            null
                    ));
                }
            }
        }
        return conflicts;
    }

    private List<Conflict> checkHeadway(TrainCatalogDto train, Timetable timetable, Route route) {
        List<Conflict> conflicts = new ArrayList<>();
        List<ScheduleStop> stops = timetable.stops();

        for (int i = 0; i < stops.size() - 1; i++) {
            ScheduleStop current = stops.get(i);
            ScheduleStop next = stops.get(i + 1);
            if (current.getScheduledDeparture() == null || next.getScheduledArrival() == null) {
                continue;
            }
            Duration travel = Duration.between(current.getScheduledDeparture(), next.getScheduledArrival());
            if (travel.isNegative() || travel.toMinutes() < 1) {
                conflicts.add(Conflict.of(
                        ConflictType.HEADWAY_VIOLATION,
                        String.format("Negative or zero travel time between stop %s and %s", current.getStopSequence(), next.getStopSequence()),
                        UUID.randomUUID(),
                        current.getScheduledDeparture(),
                        next.getScheduledArrival(),
                        train,
                        null
                ));
            }
        }
        return conflicts;
    }

    private boolean isIntervalOverlapping(Instant start1, Instant end1, Instant start2, Instant end2) {
        if (start1 == null || end1 == null || start2 == null || end2 == null) {
            return false;
        }
        return start1.isBefore(end2) && start2.isBefore(end1);
    }
}
