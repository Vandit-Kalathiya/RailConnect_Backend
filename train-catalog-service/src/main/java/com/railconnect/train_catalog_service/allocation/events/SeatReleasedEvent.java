package com.railconnect.train_catalog_service.allocation.events;

import java.time.Instant;
import java.util.List;

public record SeatReleasedEvent(
    String allocationId,
    String holdReference,
    String trainOperationId,
    String releaseReason,
    List<String> releasedSeats,
    Instant timestamp
) {}
