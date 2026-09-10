package com.railconnect.train_catalog_service.allocation.events;

import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationAssignment;

import java.time.Instant;
import java.util.List;

public record SeatAllocatedEvent(
    String allocationId,
    String requestId,
    String trainOperationId,
    String holdReference,
    Instant expiresAt,
    List<PassengerAllocationAssignment> assignments,
    String quality,
    String strategyUsed,
    Instant timestamp
) {}
