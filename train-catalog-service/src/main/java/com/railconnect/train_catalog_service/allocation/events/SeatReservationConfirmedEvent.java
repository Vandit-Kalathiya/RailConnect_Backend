package com.railconnect.train_catalog_service.allocation.events;

import java.time.Instant;
import java.util.List;

public record SeatReservationConfirmedEvent(
    String allocationId,
    String holdReference,
    String trainOperationId,
    List<String> confirmedSeats,
    Instant timestamp
) {}
