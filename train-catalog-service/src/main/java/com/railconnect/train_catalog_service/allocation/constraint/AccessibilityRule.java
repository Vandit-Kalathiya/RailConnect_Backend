package com.railconnect.train_catalog_service.allocation.constraint;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.domain.AccessibilityRequirement;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

@Component
public class AccessibilityRule implements HardConstraintRule {

    @Override
    public boolean isSatisfiedBy(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        if (passenger == null || passenger.accessibilityRequirement() == null ||
            passenger.accessibilityRequirement() == AccessibilityRequirement.NONE) {
            return true;
        }

        AccessibilityRequirement req = passenger.accessibilityRequirement();
        if (req == AccessibilityRequirement.WHEELCHAIR || req == AccessibilityRequirement.MOBILITY_ASSISTANCE) {
            // Must be accessible and lower berth / single deck
            return candidate.isAccessible() || "LOWER".equalsIgnoreCase(candidate.berthType());
        }

        if (req == AccessibilityRequirement.LOWER_DECK_MANDATORY) {
            return "SINGLE".equalsIgnoreCase(candidate.deck()) || "LOWER".equalsIgnoreCase(candidate.deck());
        }

        return true;
    }

    @Override
    public String violationCode() {
        return "ACCESSIBILITY_REQUIREMENT_UNSATISFIED";
    }

    @Override
    public String violationReason() {
        return "Seat does not satisfy passenger accessibility or wheelchair requirement";
    }
}
