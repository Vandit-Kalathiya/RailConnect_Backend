package com.railconnect.train_catalog_service.allocation.domain;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record SeatAllocationRequest(
    String requestId,
    String journeyId,
    @NotNull(message = "Train ID cannot be null")
    String trainId,
    @NotNull(message = "Train operation ID cannot be null")
    String trainOperationId,
    @NotNull(message = "Journey date cannot be null")
    LocalDate journeyDate,
    @NotNull(message = "Boarding station cannot be null")
    String boardingStation,
    @NotNull(message = "Destination station cannot be null")
    String destinationStation,
    int fromSegmentIndex,
    int toSegmentIndexExclusive,
    @NotEmpty(message = "At least one passenger is required")
    @Size(min = 1, max = 6, message = "A single booking supports a maximum of 6 passengers")
    @Valid
    List<PassengerAllocationRequest> passengers,
    @NotNull(message = "Requested class cannot be null")
    String requestedClass,
    String preferredCoach,
    String groupId,
    GroupAllocationPolicy groupPolicy,
    BookingContext bookingContext,
    long snapshotVersion
) {
    public SeatAllocationRequest {
        if (groupPolicy == null) {
            groupPolicy = GroupAllocationPolicy.defaultPolicy();
        }
        if (bookingContext == null) {
            bookingContext = BookingContext.simple("IDEM-" + System.currentTimeMillis(), "ANONYMOUS");
        }
    }
}
