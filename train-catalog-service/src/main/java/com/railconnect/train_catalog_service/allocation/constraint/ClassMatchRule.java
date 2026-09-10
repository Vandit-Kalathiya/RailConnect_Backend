package com.railconnect.train_catalog_service.allocation.constraint;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

@Component
public class ClassMatchRule implements HardConstraintRule {

    @Override
    public boolean isSatisfiedBy(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        if (candidate.travelClass() == null || request.requestedClass() == null) {
            return false;
        }
        return candidate.travelClass().equalsIgnoreCase(request.requestedClass());
    }

    @Override
    public String violationCode() {
        return "CLASS_MISMATCH";
    }

    @Override
    public String violationReason() {
        return "Seat class does not match the requested booking class";
    }
}
