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
public class ChangeHaltDurationStrategy implements ResolutionStrategy {

    @Override
    public String name() {
        return "ChangeHaltDuration";
    }

    @Override
    public Optional<Timetable> attempt(CandidateOperation candidate, Timetable timetable, List<Conflict> conflicts) {
        if (timetable == null || timetable.stops().size() <= 2) {
            return Optional.empty();
        }

        List<ScheduleStop> updatedStops = new ArrayList<>();
        boolean adjusted = false;

        for (int i = 0; i < timetable.stops().size(); i++) {
            ScheduleStop stop = timetable.stops().get(i);
            if (!stop.isSource() && !stop.isDestination() && stop.getDwellDurationSeconds() > 120) {
                int newDwell = stop.getDwellDurationSeconds() - 60;
                updatedStops.add(ScheduleStop.builder()
                        .id(stop.getId())
                        .trainOperationId(stop.getTrainOperationId())
                        .stationId(stop.getStationId())
                        .platformId(stop.getPlatformId())
                        .stopSequence(stop.getStopSequence())
                        .scheduledArrival(stop.getScheduledArrival())
                        .scheduledDeparture(stop.getScheduledArrival().plus(Duration.ofSeconds(newDwell)))
                        .dwellDurationSeconds(newDwell)
                        .isSource(stop.isSource())
                        .isDestination(stop.isDestination())
                        .build());
                adjusted = true;
            } else {
                updatedStops.add(stop);
            }
        }

        return adjusted ? Optional.of(new Timetable(updatedStops)) : Optional.empty();
    }
}
