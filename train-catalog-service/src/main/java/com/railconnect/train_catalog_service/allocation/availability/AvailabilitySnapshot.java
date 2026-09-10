package com.railconnect.train_catalog_service.allocation.availability;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public record AvailabilitySnapshot(
    String trainOperationId,
    long version,
    Map<String, SeatSegmentOccupancy> occupancyBySeat,
    Map<String, List<String>> seatsByCoach,
    Map<String, StatusCapacity> capacityByClass,
    Instant capturedAt
) {
    public StatusCapacity statusCapacity(String travelClass) {
        if (capacityByClass != null && capacityByClass.containsKey(travelClass)) {
            return capacityByClass.get(travelClass);
        }
        long freeCount = occupancyBySeat.values().stream()
            .filter(o -> travelClass.equalsIgnoreCase(o.travelClass()))
            .count();
        return StatusCapacity.standard((int) freeCount, 10, 20);
    }

    public List<SeatSegmentOccupancy> allSeats() {
        return occupancyBySeat != null ? List.copyOf(occupancyBySeat.values()) : Collections.emptyList();
    }
}
