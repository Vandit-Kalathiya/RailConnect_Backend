package com.railconnect.train_catalog_service.allocation.optimization;

import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.group.FastPathAllocator;
import com.railconnect.train_catalog_service.allocation.group.LargeGroupBranchAndBoundAllocator;
import com.railconnect.train_catalog_service.allocation.group.MediumLocalSearchAllocator;
import org.springframework.stereotype.Component;

@Component
public final class AllocationStrategySelector {

    private final FastPathAllocator fastPath;
    private final MediumLocalSearchAllocator mediumPath;
    private final LargeGroupBranchAndBoundAllocator complexPath;

    public AllocationStrategySelector(
        FastPathAllocator fastPath,
        MediumLocalSearchAllocator mediumPath,
        LargeGroupBranchAndBoundAllocator complexPath
    ) {
        this.fastPath = fastPath;
        this.mediumPath = mediumPath;
        this.complexPath = complexPath;
    }

    public AllocationStrategy select(SeatAllocationRequest request) {
        if (request == null || request.passengers() == null) {
            throw new IllegalArgumentException("Request or passengers cannot be null");
        }

        int passengerCount = request.passengers().size();
        return switch (passengerCount) {
            case 1, 2 -> fastPath;
            case 3, 4 -> mediumPath;
            case 5, 6 -> complexPath;
            default -> throw new IllegalStateException("Validated passenger count outside 1..6: " + passengerCount);
        };
    }
}
