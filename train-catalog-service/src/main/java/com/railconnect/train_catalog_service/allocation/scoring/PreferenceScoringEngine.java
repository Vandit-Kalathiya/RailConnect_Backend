package com.railconnect.train_catalog_service.allocation.scoring;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.config.ScoringWeightsConfig;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.ScoredCandidate;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class PreferenceScoringEngine {

    private final List<ScoringStrategy> strategies;
    private final AllocationProperties properties;

    public PreferenceScoringEngine(List<ScoringStrategy> strategies, AllocationProperties properties) {
        this.strategies = strategies != null ? List.copyOf(strategies) : Collections.emptyList();
        this.properties = properties;
    }

    public ScoredCandidate score(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        double total = 0.0;
        Map<String, Double> breakdown = new LinkedHashMap<>();
        ScoringWeightsConfig weights = properties != null ? properties.getWeights() : new ScoringWeightsConfig();

        for (ScoringStrategy s : strategies) {
            double raw = s.score(candidate, passenger, request, snapshot);
            double weight = weights != null ? weights.forStrategy(s.name()) : 1.0;
            double weighted = raw * weight;
            breakdown.put(s.name(), weighted);
            total += weighted;
        }

        return new ScoredCandidate(candidate, total, breakdown);
    }

    public ScoredCandidate score(
        SeatCandidate candidate,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        PassengerAllocationRequest primary = (request.passengers() != null && !request.passengers().isEmpty())
            ? request.passengers().get(0)
            : null;
        return score(candidate, primary, request, snapshot);
    }

    public Comparator<ScoredCandidate> deterministicTieBreaker() {
        return (c1, c2) -> {
            int cmp = Double.compare(c2.totalScore(), c1.totalScore());
            if (cmp != 0) return cmp;

            double group1 = c1.breakdown().getOrDefault("GroupProximity", 0.0);
            double group2 = c2.breakdown().getOrDefault("GroupProximity", 0.0);
            int groupCmp = Double.compare(group2, group1);
            if (groupCmp != 0) return groupCmp;

            double inv1 = c1.breakdown().getOrDefault("InventoryImpact", 0.0);
            double inv2 = c2.breakdown().getOrDefault("InventoryImpact", 0.0);
            int invCmp = Double.compare(inv2, inv1);
            if (invCmp != 0) return invCmp;

            return c1.candidate().seatId().compareTo(c2.candidate().seatId());
        };
    }
}
