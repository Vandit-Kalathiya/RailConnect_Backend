package com.railconnect.train_catalog_service.allocation.optimization;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationResult;
import com.railconnect.train_catalog_service.allocation.domain.ScoredCandidate;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;

import java.util.List;

public interface AllocationStrategy {

    GroupAllocationResult allocate(
        SeatAllocationRequest request,
        List<ScoredCandidate> scored,
        AvailabilitySnapshot snapshot
    );

    AllocationStrategyType type();

    default String name() {
        return type().name();
    }
}
