package com.railconnect.train_catalog_service.allocation.group;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationResult;
import com.railconnect.train_catalog_service.allocation.domain.ScoredCandidate;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.optimization.AllocationStrategy;

import java.util.List;

public interface GroupAllocationOptimizer extends AllocationStrategy {

    @Override
    GroupAllocationResult allocate(
        SeatAllocationRequest request,
        List<ScoredCandidate> scored,
        AvailabilitySnapshot snapshot
    );
}
