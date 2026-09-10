package com.railconnect.train_catalog_service.allocation.scoring;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import com.railconnect.train_catalog_service.allocation.inventory.FragmentationCalculator;
import com.railconnect.train_catalog_service.allocation.inventory.InventoryImpactEvaluator;
import org.springframework.stereotype.Component;

@Component
public class InventoryImpactStrategy implements ScoringStrategy {

    private final FragmentationCalculator fragmentationCalculator;
    private final InventoryImpactEvaluator inventoryImpactEvaluator;

    public InventoryImpactStrategy(
        FragmentationCalculator fragmentationCalculator,
        InventoryImpactEvaluator inventoryImpactEvaluator
    ) {
        this.fragmentationCalculator = fragmentationCalculator;
        this.inventoryImpactEvaluator = inventoryImpactEvaluator;
    }

    @Override
    public double score(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        double fragPenalty = fragmentationCalculator.penaltyFor(candidate, snapshot);
        double futurePenalty = inventoryImpactEvaluator.futureValuePenalty(candidate, passenger, request, snapshot);

        return -(fragPenalty + futurePenalty);
    }

    @Override
    public String name() {
        return "InventoryImpact";
    }
}
