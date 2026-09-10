package com.railconnect.train_catalog_service.allocation.scoring;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.PositionPreference;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

@Component
public class PositionPreferenceScoringStrategy implements ScoringStrategy {

    private final AllocationProperties properties;

    public PositionPreferenceScoringStrategy(AllocationProperties properties) {
        this.properties = properties;
    }

    @Override
    public double score(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        if (passenger == null || passenger.preferences() == null) {
            return 0.0;
        }

        PositionPreference posPref = passenger.preferences().position();
        if (posPref == null || posPref == PositionPreference.NO_PREFERENCE) {
            return 0.0;
        }

        var weights = properties.getWeights();
        if (posPref == PositionPreference.WINDOW && "WINDOW".equalsIgnoreCase(candidate.position())) {
            return weights.getWindowMatched();
        } else if (posPref == PositionPreference.AISLE && "AISLE".equalsIgnoreCase(candidate.position())) {
            return weights.getAisleMatched();
        }

        return 0.0;
    }

    @Override
    public String name() {
        return "PositionPreference";
    }
}
