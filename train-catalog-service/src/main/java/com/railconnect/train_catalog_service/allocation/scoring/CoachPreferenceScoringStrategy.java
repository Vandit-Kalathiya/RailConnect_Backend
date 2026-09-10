package com.railconnect.train_catalog_service.allocation.scoring;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

@Component
public class CoachPreferenceScoringStrategy implements ScoringStrategy {

    private final AllocationProperties properties;

    public CoachPreferenceScoringStrategy(AllocationProperties properties) {
        this.properties = properties;
    }

    @Override
    public double score(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        if (request == null || request.preferredCoach() == null || request.preferredCoach().isBlank()) {
            return 0.0;
        }

        if (request.preferredCoach().equalsIgnoreCase(candidate.coachNumber())) {
            return properties.getWeights().getPreferredCoachMatched();
        }

        return 0.0;
    }

    @Override
    public String name() {
        return "CoachPreference";
    }
}
