package com.railconnect.train_catalog_service.allocation.constraint;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.availability.SeatSegmentOccupancy;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

@Component
public class JourneyAvailabilityRule implements HardConstraintRule {

    @Override
    public boolean isSatisfiedBy(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        SeatSegmentOccupancy occupancy = snapshot.occupancyBySeat().get(candidate.seatId());
        if (occupancy == null) {
            return false;
        }
        return occupancy.isFreeFor(request.fromSegmentIndex(), request.toSegmentIndexExclusive());
    }

    @Override
    public String violationCode() {
        return "SEGMENT_NOT_AVAILABLE";
    }

    @Override
    public String violationReason() {
        return "Seat is already occupied for part or all of the requested journey segments";
    }
}
