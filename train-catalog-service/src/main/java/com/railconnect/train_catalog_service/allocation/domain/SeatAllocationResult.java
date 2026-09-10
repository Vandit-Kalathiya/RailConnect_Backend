package com.railconnect.train_catalog_service.allocation.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

public record SeatAllocationResult(
    String allocationId,
    String requestId,
    String trainOperationId,
    AllocationStatus status,
    AllocationQuality quality,
    String holdReference,
    Instant expiresAt,
    List<PassengerAllocationAssignment> assignments,
    AllocationExplanation explanation,
    String strategyUsed,
    String failureReason,
    Instant timestamp
) {
    public static SeatAllocationResult success(
        String allocationId,
        String requestId,
        String trainOperationId,
        AllocationStatus status,
        AllocationQuality quality,
        String holdReference,
        Instant expiresAt,
        List<PassengerAllocationAssignment> assignments,
        AllocationExplanation explanation,
        String strategyUsed
    ) {
        return new SeatAllocationResult(
            allocationId,
            requestId,
            trainOperationId,
            status,
            quality,
            holdReference,
            expiresAt,
            assignments,
            explanation,
            strategyUsed,
            null,
            Instant.now()
        );
    }

    public static SeatAllocationResult failed(String requestId, String trainOperationId, String failureReason, AllocationQuality quality) {
        return new SeatAllocationResult(
            null,
            requestId,
            trainOperationId,
            AllocationStatus.FAILED,
            quality != null ? quality : AllocationQuality.FAILED,
            null,
            null,
            Collections.emptyList(),
            null,
            "NONE",
            failureReason,
            Instant.now()
        );
    }
}
