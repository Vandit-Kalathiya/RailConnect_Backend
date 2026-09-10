package com.railconnect.train_catalog_service.allocation.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public record GroupAllocationResult(
    List<PassengerAllocationAssignment> assignments,
    double totalScore,
    AllocationQuality quality,
    boolean feasible,
    String failureReason,
    Map<String, Object> metadata
) {
    public static GroupAllocationResult of(List<PassengerAllocationAssignment> assignments, double totalScore, AllocationQuality quality) {
        return new GroupAllocationResult(assignments, totalScore, quality, true, null, Collections.emptyMap());
    }

    public static GroupAllocationResult infeasible(String reason) {
        return new GroupAllocationResult(Collections.emptyList(), 0.0, AllocationQuality.INFEASIBLE, false, reason, Collections.emptyMap());
    }

    public static GroupAllocationResult regret(String reason) {
        return new GroupAllocationResult(Collections.emptyList(), 0.0, AllocationQuality.FAILED, false, reason, Collections.emptyMap());
    }

    public GroupAllocationResult withOverflowStatuses(List<PassengerAllocationAssignment> overflow) {
        List<PassengerAllocationAssignment> merged = new ArrayList<>(assignments != null ? assignments : Collections.emptyList());
        if (overflow != null) {
            merged.addAll(overflow);
        }
        Map<String, Object> newMeta = new HashMap<>(metadata != null ? metadata : Collections.emptyMap());
        newMeta.put("hasOverflow", true);
        newMeta.put("overflowCount", overflow != null ? overflow.size() : 0);
        AllocationQuality newQuality = (quality == AllocationQuality.FAILED || quality == AllocationQuality.INFEASIBLE)
            ? AllocationQuality.COMPROMISED
            : quality;
        return new GroupAllocationResult(merged, totalScore, newQuality, true, null, newMeta);
    }
}
