package com.railconnect.train_catalog_service.allocation.scoring;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.BerthTypePreference;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.PreferenceStrength;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

@Component
public class BerthPreferenceScoringStrategy implements ScoringStrategy {

    private final AllocationProperties properties;

    public BerthPreferenceScoringStrategy(AllocationProperties properties) {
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

        BerthTypePreference berthPref = passenger.preferences().berthType();
        if (berthPref == null || berthPref == BerthTypePreference.NO_PREFERENCE) {
            return 0.0;
        }

        var weights = properties.getWeights();
        double multiplier = passenger.preferences().berthStrength() == PreferenceStrength.STRONG ? 1.2 : 1.0;

        if (berthPref.name().equalsIgnoreCase(candidate.berthType())) {
            double baseMatch = switch (berthPref) {
                case LOWER -> weights.getLowerBerthMatched();
                case UPPER -> weights.getUpperBerthMatched();
                case MIDDLE -> weights.getMiddleBerthMatched();
                case SIDE_LOWER -> weights.getSideLowerMatched();
                case SIDE_UPPER -> weights.getSideUpperMatched();
                default -> 50.0;
            };
            return baseMatch * multiplier;
        } else {
            // Unwanted / non-matching berth penalty if passenger specifically asked for a berth
            if (passenger.preferences().berthStrength() == PreferenceStrength.STRONG) {
                return -weights.getUnwantedBerthPenalty();
            }
            return -20.0;
        }
    }

    @Override
    public String name() {
        return "BerthPreference";
    }
}
