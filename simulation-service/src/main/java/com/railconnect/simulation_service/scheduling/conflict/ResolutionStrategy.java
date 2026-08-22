package com.railconnect.simulation_service.scheduling.conflict;

import com.railconnect.simulation_service.scheduling.generator.CandidateOperation;
import com.railconnect.simulation_service.scheduling.timetable.Timetable;

import java.util.List;
import java.util.Optional;

public interface ResolutionStrategy {
    String name();
    Optional<Timetable> attempt(CandidateOperation candidate, Timetable timetable, List<Conflict> conflicts);
}
