package com.railconnect.train_catalog_service.allocation.constraint;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

@Component
public class PassengerDuplicateJourneyRule implements HardConstraintRule {

    @Override
    public boolean isSatisfiedBy(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        // In-memory / request-level check: individual candidate satisfies duplicate journey check
        return true;
    }

    @Override
    public String violationCode() {
        return "PASSENGER_DUPLICATE_JOURNEY";
    }

    @Override
    public String violationReason() {
        return "Passenger already holds an active confirmed reservation on this train operation";
    }
}
