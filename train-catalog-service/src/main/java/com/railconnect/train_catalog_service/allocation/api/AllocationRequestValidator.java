package com.railconnect.train_catalog_service.allocation.api;

import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

@Component
public class AllocationRequestValidator {

    private final AllocationProperties properties;

    public AllocationRequestValidator(AllocationProperties properties) {
        this.properties = properties;
    }

    public void validateOrThrow(SeatAllocationRequest request) {
        if (request == null) {
            throw new InvalidAllocationRequestException("NULL_REQUEST", "Seat allocation request cannot be null");
        }

        if (request.passengers() == null || request.passengers().isEmpty()) {
            throw new InvalidAllocationRequestException("EMPTY_PASSENGER_LIST", "At least one passenger is required");
        }

        int maxAllowed = properties != null ? properties.getMaxPassengersPerBooking() : 6;
        if (request.passengers().size() > maxAllowed) {
            throw new InvalidAllocationRequestException(
                "GROUP_SIZE_EXCEEDED",
                "A single booking supports a maximum of %d passengers".formatted(maxAllowed)
            );
        }

        if (request.bookingContext() != null && "TATKAL".equalsIgnoreCase(request.bookingContext().priority())) {
            if (request.passengers().size() > 4) {
                throw new InvalidAllocationRequestException(
                    "TATKAL_GROUP_SIZE_EXCEEDED",
                    "Tatkal bookings support a maximum of 4 passengers"
                );
            }
        }

        Set<String> seenIds = new HashSet<>();
        for (PassengerAllocationRequest passenger : request.passengers()) {
            if (passenger == null) {
                throw new InvalidAllocationRequestException("MALFORMED_PASSENGER", "Passenger entry cannot be null");
            }
            if (passenger.passengerId() == null || passenger.passengerId().isBlank()) {
                throw new InvalidAllocationRequestException("INVALID_PASSENGER_ID", "Passenger ID cannot be blank");
            }
            if (!seenIds.add(passenger.passengerId())) {
                throw new InvalidAllocationRequestException(
                    "DUPLICATE_PASSENGER",
                    "Duplicate passengerId detected: " + passenger.passengerId()
                );
            }
        }

        if (request.trainOperationId() == null || request.trainOperationId().isBlank()) {
            throw new InvalidAllocationRequestException("INVALID_TRAIN_OPERATION", "trainOperationId cannot be blank");
        }

        if (request.requestedClass() == null || request.requestedClass().isBlank()) {
            throw new InvalidAllocationRequestException("INVALID_CLASS", "requestedClass cannot be blank");
        }

        if (request.fromSegmentIndex() < 0 || request.toSegmentIndexExclusive() <= request.fromSegmentIndex()) {
            throw new InvalidAllocationRequestException(
                "INCONSISTENT_JOURNEY_SEGMENT",
                "Journey segment range is invalid: [%d, %d)".formatted(request.fromSegmentIndex(), request.toSegmentIndexExclusive())
            );
        }

        if (request.boardingStation() == null || request.destinationStation() == null ||
            request.boardingStation().equalsIgnoreCase(request.destinationStation())) {
            throw new InvalidAllocationRequestException(
                "INCONSISTENT_JOURNEY_SEGMENT",
                "Boarding and destination station must be distinct"
            );
        }
    }
}
