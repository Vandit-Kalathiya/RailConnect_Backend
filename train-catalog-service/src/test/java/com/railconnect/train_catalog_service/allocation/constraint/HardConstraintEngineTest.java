package com.railconnect.train_catalog_service.allocation.constraint;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.availability.SeatSegmentOccupancy;
import com.railconnect.train_catalog_service.allocation.domain.AccessibilityRequirement;
import com.railconnect.train_catalog_service.allocation.domain.BerthTypePreference;
import com.railconnect.train_catalog_service.allocation.domain.BookingContext;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationPolicy;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.PositionPreference;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HardConstraintEngineTest {

    private HardConstraintEngine engine;
    private JourneyAvailabilityRule journeyRule;
    private ClassMatchRule classRule;
    private AccessibilityRule accessRule;
    private CoachCompatibilityRule coachRule;
    private PassengerDuplicateJourneyRule dupRule;

    @BeforeEach
    void setUp() {
        journeyRule = new JourneyAvailabilityRule();
        classRule = new ClassMatchRule();
        accessRule = new AccessibilityRule();
        coachRule = new CoachCompatibilityRule();
        dupRule = new PassengerDuplicateJourneyRule();

        engine = new HardConstraintEngine(List.of(journeyRule, classRule, accessRule, coachRule, dupRule));
    }

    private AvailabilitySnapshot createSnapshot(String seatId, int fromOccupied, int toOccupied) {
        BitSet occupied = new BitSet();
        if (fromOccupied >= 0 && toOccupied >= 0) {
            occupied.set(fromOccupied, toOccupied);
        }
        SeatSegmentOccupancy occ = new SeatSegmentOccupancy(
            seatId, "OP1", "S1", 21, "SLEEPER", "LOWER", "WINDOW", true, false, "SINGLE", occupied, 1L
        );
        return new AvailabilitySnapshot(
            "OP1", 1L, Map.of(seatId, occ), Map.of("S1", List.of(seatId)), Collections.emptyMap(), Instant.now()
        );
    }

    @Test
    @DisplayName("Journey availability: free seat passes, overlapping occupied seat fails")
    void journeyAvailabilityFiltering() {
        SeatCandidate candidate = new SeatCandidate("SEAT-1", "S1", "S1", 21, "SLEEPER", "LOWER", "WINDOW", true, false, "SINGLE", 100.0);
        PassengerAllocationRequest pax = PassengerAllocationRequest.create("P1", "Alice", 30, "F", BerthTypePreference.LOWER, PositionPreference.WINDOW);

        // Requested: segments [0, 3)
        SeatAllocationRequest req = new SeatAllocationRequest(
            "REQ-1", "J1", "T1", "OP1", LocalDate.now().plusDays(2),
            "ADI", "ST", 0, 3, List.of(pax), "SLEEPER", null, "G1",
            GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-1", "U1"), 1L
        );

        // Case A: Seat occupied on segment [3, 5) (non-overlapping) -> should PASS
        AvailabilitySnapshot freeSnapshot = createSnapshot("SEAT-1", 3, 5);
        List<SeatCandidate> filteredFree = engine.filter(List.of(candidate), req, freeSnapshot);
        assertEquals(1, filteredFree.size());

        // Case B: Seat occupied on segment [1, 2) (overlapping) -> should FAIL
        AvailabilitySnapshot occupiedSnapshot = createSnapshot("SEAT-1", 1, 2);
        List<SeatCandidate> filteredOccupied = engine.filter(List.of(candidate), req, occupiedSnapshot);
        assertEquals(0, filteredOccupied.size());
    }

    @Test
    @DisplayName("Class mismatch is excluded before scoring")
    void classMatchFiltering() {
        SeatCandidate acSeat = new SeatCandidate("SEAT-AC", "B1", "B1", 10, "3A", "LOWER", "WINDOW", false, false, "SINGLE", 100.0);
        PassengerAllocationRequest pax = PassengerAllocationRequest.create("P1", "Alice", 30, "F", BerthTypePreference.LOWER, PositionPreference.WINDOW);
        SeatAllocationRequest sleeperReq = new SeatAllocationRequest(
            "REQ-1", "J1", "T1", "OP1", LocalDate.now().plusDays(2),
            "ADI", "ST", 0, 3, List.of(pax), "SLEEPER", null, "G1",
            GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-1", "U1"), 1L
        );

        AvailabilitySnapshot snap = createSnapshot("SEAT-AC", -1, -1);
        List<SeatCandidate> result = engine.filter(List.of(acSeat), sleeperReq, snap);
        assertTrue(result.isEmpty());
    }

    @Test
    @DisplayName("Wheelchair accessibility requirement requires accessible or lower berth")
    void accessibilityEnforcement() {
        SeatCandidate upperSeat = new SeatCandidate("SEAT-UPPER", "S1", "S1", 3, "SLEEPER", "UPPER", "AISLE", false, false, "SINGLE", 100.0);
        SeatCandidate lowerSeat = new SeatCandidate("SEAT-LOWER", "S1", "S1", 1, "SLEEPER", "LOWER", "WINDOW", true, false, "SINGLE", 100.0);

        PassengerAllocationRequest wheelchairPax = new PassengerAllocationRequest(
            "P1", "Bob", 65, "M", com.railconnect.train_catalog_service.allocation.domain.PassengerType.SENIOR,
            AccessibilityRequirement.WHEELCHAIR,
            com.railconnect.train_catalog_service.allocation.domain.SeatPreferenceProfile.defaultProfile()
        );

        SeatAllocationRequest req = new SeatAllocationRequest(
            "REQ-1", "J1", "T1", "OP1", LocalDate.now().plusDays(2),
            "ADI", "ST", 0, 3, List.of(wheelchairPax), "SLEEPER", null, "G1",
            GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-1", "U1"), 1L
        );

        SeatSegmentOccupancy occUpper = new SeatSegmentOccupancy("SEAT-UPPER", "OP1", "S1", 3, "SLEEPER", "UPPER", "AISLE", false, false, "SINGLE", new BitSet(), 1L);
        SeatSegmentOccupancy occLower = new SeatSegmentOccupancy("SEAT-LOWER", "OP1", "S1", 1, "SLEEPER", "LOWER", "WINDOW", true, false, "SINGLE", new BitSet(), 1L);
        AvailabilitySnapshot snap = new AvailabilitySnapshot("OP1", 1L, Map.of("SEAT-UPPER", occUpper, "SEAT-LOWER", occLower), Map.of("S1", List.of("SEAT-UPPER", "SEAT-LOWER")), Collections.emptyMap(), Instant.now());
        assertFalse(engine.isCandidateFeasibleForPassenger(upperSeat, wheelchairPax, req, snap));
        assertTrue(engine.isCandidateFeasibleForPassenger(lowerSeat, wheelchairPax, req, snap));
    }
}
