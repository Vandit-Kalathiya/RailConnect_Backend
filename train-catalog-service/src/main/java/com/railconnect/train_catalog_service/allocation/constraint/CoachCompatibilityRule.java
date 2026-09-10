package com.railconnect.train_catalog_service.allocation.constraint;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

@Component
public class CoachCompatibilityRule implements HardConstraintRule {

    @Override
    public boolean isSatisfiedBy(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        if (candidate.coachNumber() == null || candidate.coachNumber().isBlank()) {
            return false;
        }
        return true;
    }

    @Override
    public String violationCode() {
        return "COACH_INCOMPATIBLE";
    }

    @Override
    public String violationReason() {
        return "Coach is invalid or marked unavailable for booking";
    }
}
