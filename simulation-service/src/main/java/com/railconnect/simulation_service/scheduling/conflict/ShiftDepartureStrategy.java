package com.railconnect.simulation_service.scheduling.conflict;

import com.railconnect.simulation_service.domain.train.ScheduleStop;
import com.railconnect.simulation_service.scheduling.generator.CandidateOperation;
import com.railconnect.simulation_service.scheduling.timetable.Timetable;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
public class ShiftDepartureStrategy implements ResolutionStrategy {

    private static final Duration SHIFT_INCREMENT = Duration.ofMinutes(30);

    @Override
    public String name() {
        return "ShiftDeparture";
    }

    @Override
    public Optional<Timetable> attempt(CandidateOperation candidate, Timetable timetable, List<Conflict> conflicts) {
        if (timetable == null || timetable.stops().isEmpty()) {
            return Optional.empty();
        }

        List<ScheduleStop> shiftedStops = new ArrayList<>();
        for (ScheduleStop stop : timetable.stops()) {
            shiftedStops.add(ScheduleStop.builder()
                    .id(stop.getId())
                    .trainOperationId(stop.getTrainOperationId())
                    .stationId(stop.getStationId())
                    .platformId(stop.getPlatformId())
                    .stopSequence(stop.getStopSequence())
                    .scheduledArrival(stop.getScheduledArrival() != null ? stop.getScheduledArrival().plus(SHIFT_INCREMENT) : null)
                    .scheduledDeparture(stop.getScheduledDeparture() != null ? stop.getScheduledDeparture().plus(SHIFT_INCREMENT) : null)
                    .dwellDurationSeconds(stop.getDwellDurationSeconds())
                    .isSource(stop.isSource())
                    .isDestination(stop.isDestination())
                    .build());
        }

        return Optional.of(new Timetable(shiftedStops));
    }
}
