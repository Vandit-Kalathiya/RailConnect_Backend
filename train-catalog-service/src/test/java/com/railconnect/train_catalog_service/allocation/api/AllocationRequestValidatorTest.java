package com.railconnect.train_catalog_service.allocation.api;

import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.BerthTypePreference;
import com.railconnect.train_catalog_service.allocation.domain.BookingContext;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationPolicy;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.PositionPreference;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AllocationRequestValidatorTest {

    private AllocationRequestValidator validator;
    private AllocationProperties properties;

    @BeforeEach
    void setUp() {
        properties = new AllocationProperties();
        validator = new AllocationRequestValidator(properties);
    }

    private SeatAllocationRequest createRequest(int passengerCount) {
        List<PassengerAllocationRequest> passengers = new ArrayList<>();
        for (int i = 1; i <= passengerCount; i++) {
            passengers.add(PassengerAllocationRequest.create(
                "PAX-" + i, "Passenger " + i, 30, "M", BerthTypePreference.LOWER, PositionPreference.WINDOW
            ));
        }
        return new SeatAllocationRequest(
            "REQ-1", "JOURNEY-1", "TRAIN-1", "OP-1", LocalDate.now().plusDays(5),
            "ADI", "ST", 0, 5, passengers, "SLEEPER", null, "GRP-1",
            GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-1", "USER-1"), 0L
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6})
    @DisplayName("Valid passenger counts between 1 and 6 pass validation")
    void validPassengerCounts(int count) {
        SeatAllocationRequest request = createRequest(count);
        assertDoesNotThrow(() -> validator.validateOrThrow(request));
    }

    @Test
    @DisplayName("0 passengers is rejected with EMPTY_PASSENGER_LIST")
    void zeroPassengersRejected() {
        SeatAllocationRequest request = new SeatAllocationRequest(
            "REQ-1", "JOURNEY-1", "TRAIN-1", "OP-1", LocalDate.now().plusDays(5),
            "ADI", "ST", 0, 5, Collections.emptyList(), "SLEEPER", null, "GRP-1",
            GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-1", "USER-1"), 0L
        );

        InvalidAllocationRequestException ex = assertThrows(
            InvalidAllocationRequestException.class,
            () -> validator.validateOrThrow(request)
        );
        assertEquals("EMPTY_PASSENGER_LIST", ex.getErrorCode());
    }

    @ParameterizedTest
    @ValueSource(ints = {7, 8, 10, 20})
    @DisplayName("7+ passengers is rejected with GROUP_SIZE_EXCEEDED")
    void oversizedPassengersRejected(int count) {
        SeatAllocationRequest request = createRequest(count);

        InvalidAllocationRequestException ex = assertThrows(
            InvalidAllocationRequestException.class,
            () -> validator.validateOrThrow(request)
        );
        assertEquals("GROUP_SIZE_EXCEEDED", ex.getErrorCode());
    }

    @Test
    @DisplayName("Duplicate passenger IDs is rejected with DUPLICATE_PASSENGER")
    void duplicatePassengerIdRejected() {
        List<PassengerAllocationRequest> passengers = List.of(
            PassengerAllocationRequest.create("PAX-1", "Alice", 30, "F", BerthTypePreference.LOWER, PositionPreference.WINDOW),
            PassengerAllocationRequest.create("PAX-1", "Alice Clone", 30, "F", BerthTypePreference.UPPER, PositionPreference.AISLE)
        );
        SeatAllocationRequest request = new SeatAllocationRequest(
            "REQ-1", "JOURNEY-1", "TRAIN-1", "OP-1", LocalDate.now().plusDays(5),
            "ADI", "ST", 0, 5, passengers, "SLEEPER", null, "GRP-1",
            GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-1", "USER-1"), 0L
        );

        InvalidAllocationRequestException ex = assertThrows(
            InvalidAllocationRequestException.class,
            () -> validator.validateOrThrow(request)
        );
        assertEquals("DUPLICATE_PASSENGER", ex.getErrorCode());
    }

    @Test
    @DisplayName("Inconsistent segment indices is rejected with INCONSISTENT_JOURNEY_SEGMENT")
    void invalidSegmentIndicesRejected() {
        SeatAllocationRequest request = new SeatAllocationRequest(
            "REQ-1", "JOURNEY-1", "TRAIN-1", "OP-1", LocalDate.now().plusDays(5),
            "ADI", "ST", 5, 2, List.of(PassengerAllocationRequest.create("P1", "A", 25, "M", BerthTypePreference.LOWER, PositionPreference.WINDOW)),
            "SLEEPER", null, "GRP-1", GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-1", "USER-1"), 0L
        );

        InvalidAllocationRequestException ex = assertThrows(
            InvalidAllocationRequestException.class,
            () -> validator.validateOrThrow(request)
        );
        assertEquals("INCONSISTENT_JOURNEY_SEGMENT", ex.getErrorCode());
    }

    @Test
    @DisplayName("Tatkal quota with >4 passengers is rejected with TATKAL_GROUP_SIZE_EXCEEDED")
    void tatkalOversizedRejected() {
        SeatAllocationRequest request = new SeatAllocationRequest(
            "REQ-1", "JOURNEY-1", "TRAIN-1", "OP-1", LocalDate.now().plusDays(5),
            "ADI", "ST", 0, 3, createRequest(5).passengers(),
            "SLEEPER", null, "GRP-1", GroupAllocationPolicy.defaultPolicy(),
            new BookingContext("WEB", "TATKAL", "IDEM-1", "U1"), 0L
        );

        InvalidAllocationRequestException ex = assertThrows(
            InvalidAllocationRequestException.class,
            () -> validator.validateOrThrow(request)
        );
        assertEquals("TATKAL_GROUP_SIZE_EXCEEDED", ex.getErrorCode());
    }
}
