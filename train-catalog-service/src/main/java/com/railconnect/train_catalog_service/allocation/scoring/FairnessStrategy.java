package com.railconnect.train_catalog_service.allocation.scoring;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.PassengerType;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

@Component
public class FairnessStrategy implements ScoringStrategy {

    private final AllocationProperties properties;

    public FairnessStrategy(AllocationProperties properties) {
        this.properties = properties;
    }

    @Override
    public double score(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        if (passenger == null) {
            return 0.0;
        }

        double score = 0.0;
        var weights = properties.getWeights();

        // Give senior citizens preference for lower berths
        if (passenger.type() == PassengerType.SENIOR && "LOWER".equalsIgnoreCase(candidate.berthType())) {
            score += weights.getFairnessWeight() * 1.5;
        }

        // Family with young children on lower or middle berths
        if (passenger.type() == PassengerType.CHILD && ("LOWER".equalsIgnoreCase(candidate.berthType()) || "MIDDLE".equalsIgnoreCase(candidate.berthType()))) {
            score += weights.getFairnessWeight();
        }

        return score;
    }

    @Override
    public String name() {
        return "Fairness";
    }
}
