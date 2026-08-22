package com.railconnect.simulation_service.scheduling.conflict;

import com.railconnect.simulation_service.scheduling.generator.CandidateOperation;
import com.railconnect.simulation_service.scheduling.generator.Route;
import com.railconnect.simulation_service.scheduling.timetable.Timetable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
public class ConflictResolver {

    private final List<ResolutionStrategy> strategies;
    private final ConflictValidator conflictValidator;

    public ConflictResolver(List<ResolutionStrategy> strategies, ConflictValidator conflictValidator) {
        this.strategies = strategies;
        this.conflictValidator = conflictValidator;
    }

    public ResolutionResult resolve(CandidateOperation candidate, Timetable timetable, Route route, List<Conflict> conflicts) {
        if (conflicts == null || conflicts.isEmpty()) {
            return ResolutionResult.resolved(timetable, "None");
        }

        for (ResolutionStrategy strategy : strategies) {
            Optional<Timetable> candidateTimetable = strategy.attempt(candidate, timetable, conflicts);
            if (candidateTimetable.isPresent()) {
                List<Conflict> remainingConflicts = conflictValidator.validate(candidate, candidateTimetable.get(), route);
                if (remainingConflicts.isEmpty()) {
                    return ResolutionResult.resolved(candidateTimetable.get(), strategy.name());
                }
            }
        }

        return ResolutionResult.rejected("No viable resolution found across configured strategies");
    }
}
