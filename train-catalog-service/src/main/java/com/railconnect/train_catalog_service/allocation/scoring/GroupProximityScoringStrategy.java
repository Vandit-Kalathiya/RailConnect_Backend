package com.railconnect.train_catalog_service.allocation.scoring;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

@Component
public class GroupProximityScoringStrategy implements ScoringStrategy {

    private final AllocationProperties properties;

    public GroupProximityScoringStrategy(AllocationProperties properties) {
        this.properties = properties;
    }

    @Override
    public double score(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        if (request == null || request.passengers().size() <= 1) {
            return 0.0;
        }

        double score = 0.0;
        var weights = properties.getWeights();

        // If companion specified
        if (passenger != null && passenger.preferences() != null && passenger.preferences().nearPassengerId() != null) {
            score += weights.getCompanionProximity();
        }

        // Family adjacency bonus
        if (request.groupPolicy() != null && request.groupPolicy().keepTogether()) {
            score += weights.getFamilyAdjacency();
        }

        return score;
    }

    @Override
    public String name() {
        return "GroupProximity";
    }
}
