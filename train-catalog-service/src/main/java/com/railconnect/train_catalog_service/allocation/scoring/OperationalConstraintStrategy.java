package com.railconnect.train_catalog_service.allocation.scoring;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

@Component
public class OperationalConstraintStrategy implements ScoringStrategy {

    private final AllocationProperties properties;

    public OperationalConstraintStrategy(AllocationProperties properties) {
        this.properties = properties;
    }

    @Override
    public double score(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        double score = 0.0;
        var weights = properties.getWeights();

        // Disprefer near lavatory
        if (candidate.isNearLavatory()) {
            score -= weights.getNearLavatoryPenalty();
        }

        // Coach balancing bonus: distribute load evenly
        score += weights.getCoachBalancingBonus();

        return score;
    }

    @Override
    public String name() {
        return "OperationalConstraint";
    }
}
