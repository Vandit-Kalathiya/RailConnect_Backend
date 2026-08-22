package com.railconnect.simulation_service.scheduling.conflict;

import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.scheduling.generator.CandidateOperation;
import com.railconnect.simulation_service.scheduling.timetable.Timetable;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
public class ChangePlatformStrategy implements ResolutionStrategy {

    @Override
    public String name() {
        return "ChangePlatform";
    }

    @Override
    public Optional<Timetable> attempt(CandidateOperation candidate, Timetable timetable, List<Conflict> conflicts) {
        if (timetable == null || conflicts.isEmpty()) {
            return Optional.empty();
        }

        List<ScheduleStop> updatedStops = new ArrayList<>();
        boolean changed = false;

        for (ScheduleStop stop : timetable.stops()) {
            String currentPlatform = stop.getPlatformNumber() != null ? stop.getPlatformNumber() : "1";
            String newPlatform = "1".equals(currentPlatform) ? "2" : "1";

            updatedStops.add(ScheduleStop.builder()
                    .id(stop.getId())
                    .trainOperationId(stop.getTrainOperationId())
                    .stationCode(stop.getStationCode())
                    .stationName(stop.getStationName())
                    .platformNumber(newPlatform)
                    .stopSequence(stop.getStopSequence())
                    .scheduledArrival(stop.getScheduledArrival())
                    .scheduledDeparture(stop.getScheduledDeparture())
                    .dwellDurationSeconds(stop.getDwellDurationSeconds())
                    .distanceKm(stop.getDistanceKm())
                    .dayNumber(stop.getDayNumber())
                    .isSource(stop.isSource())
                    .isDestination(stop.isDestination())
                    .build());
            changed = true;
        }

        return changed ? Optional.of(new Timetable(updatedStops)) : Optional.empty();
    }
}
