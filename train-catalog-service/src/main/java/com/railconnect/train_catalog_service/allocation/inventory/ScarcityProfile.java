package com.railconnect.train_catalog_service.allocation.inventory;

import java.util.Map;

public record ScarcityProfile(
    String coachNumber,
    Map<String, Integer> remainingByBerthType,
    Map<String, Integer> totalByBerthType
) {
    public boolean isScarce(String berthType) {
        if (remainingByBerthType == null || !remainingByBerthType.containsKey(berthType)) {
            return false;
        }
        int remaining = remainingByBerthType.get(berthType);
        int total = totalByBerthType != null ? totalByBerthType.getOrDefault(berthType, 1) : 1;
        // Scarce if 2 or fewer remain, or less than 15% of total
        return remaining <= 2 || (double) remaining / total <= 0.15;
    }
}
