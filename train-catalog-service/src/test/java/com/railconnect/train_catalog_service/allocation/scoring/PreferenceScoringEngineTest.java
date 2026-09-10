package com.railconnect.train_catalog_service.allocation.scoring;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.availability.SeatSegmentOccupancy;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.BerthTypePreference;
import com.railconnect.train_catalog_service.allocation.domain.BookingContext;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationPolicy;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.PositionPreference;
import com.railconnect.train_catalog_service.allocation.domain.PreferenceStrength;
import com.railconnect.train_catalog_service.allocation.domain.ScoredCandidate;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import com.railconnect.train_catalog_service.allocation.domain.SeatPreferenceProfile;
import com.railconnect.train_catalog_service.allocation.inventory.FragmentationCalculator;
import com.railconnect.train_catalog_service.allocation.inventory.InventoryImpactEvaluator;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreferenceScoringEngineTest {

    private PreferenceScoringEngine scoringEngine;
    private AllocationProperties properties;

    @BeforeEach
    void setUp() {
        properties = new AllocationProperties();
        FragmentationCalculator fragCalc = new FragmentationCalculator(properties);
        InventoryImpactEvaluator invEval = new InventoryImpactEvaluator(properties);

        List<ScoringStrategy> strategies = List.of(
            new BerthPreferenceScoringStrategy(properties),
            new PositionPreferenceScoringStrategy(properties),
            new CoachPreferenceScoringStrategy(properties),
            new GroupProximityScoringStrategy(properties),
            new InventoryImpactStrategy(fragCalc, invEval),
            new FairnessStrategy(properties),
            new OperationalConstraintStrategy(properties)
        );

        scoringEngine = new PreferenceScoringEngine(strategies, properties);
    }

    private AvailabilitySnapshot createMockSnapshot() {
        SeatSegmentOccupancy s1 = new SeatSegmentOccupancy("S1-1", "OP1", "S1", 1, "SLEEPER", "LOWER", "WINDOW", true, false, "SINGLE", new BitSet(), 1L);
        SeatSegmentOccupancy s2 = new SeatSegmentOccupancy("S1-2", "OP1", "S1", 2, "SLEEPER", "MIDDLE", "AISLE", false, false, "SINGLE", new BitSet(), 1L);
        SeatSegmentOccupancy s3 = new SeatSegmentOccupancy("S1-3", "OP1", "S1", 3, "SLEEPER", "UPPER", "AISLE", false, false, "SINGLE", new BitSet(), 1L);

        Map<String, SeatSegmentOccupancy> map = Map.of("S1-1", s1, "S1-2", s2, "S1-3", s3);
        Map<String, List<String>> byCoach = Map.of("S1", List.of("S1-1", "S1-2", "S1-3"));
        return new AvailabilitySnapshot("OP1", 1L, map, byCoach, Collections.emptyMap(), Instant.now());
    }

    @Test
    @DisplayName("Lower berth and window match yields highest score")
    void lowerBerthWindowScoring() {
        AvailabilitySnapshot snapshot = createMockSnapshot();
        SeatCandidate lowerWindow = new SeatCandidate("S1-1", "S1", "S1", 1, "SLEEPER", "LOWER", "WINDOW", true, false, "SINGLE", 100.0);
        SeatCandidate upperAisle = new SeatCandidate("S1-3", "S1", "S1", 3, "SLEEPER", "UPPER", "AISLE", false, false, "SINGLE", 100.0);

        SeatPreferenceProfile prefs = new SeatPreferenceProfile(
            BerthTypePreference.LOWER, PositionPreference.WINDOW, null, Collections.emptySet(), PreferenceStrength.STRONG, PreferenceStrength.STRONG
        );
        PassengerAllocationRequest pax = new PassengerAllocationRequest(
            "P1", "John", 40, "M", com.railconnect.train_catalog_service.allocation.domain.PassengerType.ADULT,
            com.railconnect.train_catalog_service.allocation.domain.AccessibilityRequirement.NONE, prefs
        );
        SeatAllocationRequest req = new SeatAllocationRequest(
            "REQ-1", "J1", "T1", "OP1", LocalDate.now().plusDays(2),
            "ADI", "ST", 0, 3, List.of(pax), "SLEEPER", null, "G1",
            GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-1", "U1"), 1L
        );

        ScoredCandidate scLower = scoringEngine.score(lowerWindow, pax, req, snapshot);
        ScoredCandidate scUpper = scoringEngine.score(upperAisle, pax, req, snapshot);

        assertTrue(scLower.totalScore() > scUpper.totalScore());
        assertTrue(scLower.breakdown().containsKey("BerthPreference"));
        assertTrue(scLower.breakdown().get("BerthPreference") > 0);
    }

    @Test
    @DisplayName("Deterministic tie-breaking guarantee: identical inputs produce identical order")
    void determinismAndTieBreaking() {
        AvailabilitySnapshot snapshot = createMockSnapshot();
        SeatCandidate c1 = new SeatCandidate("S1-1", "S1", "S1", 1, "SLEEPER", "LOWER", "WINDOW", false, false, "SINGLE", 100.0);
        SeatCandidate c2 = new SeatCandidate("S1-2", "S1", "S1", 2, "SLEEPER", "LOWER", "WINDOW", false, false, "SINGLE", 100.0);

        PassengerAllocationRequest pax = PassengerAllocationRequest.create("P1", "Alice", 30, "F", BerthTypePreference.NO_PREFERENCE, PositionPreference.NO_PREFERENCE);
        SeatAllocationRequest req = new SeatAllocationRequest(
            "REQ-1", "J1", "T1", "OP1", LocalDate.now().plusDays(2),
            "ADI", "ST", 0, 3, List.of(pax), "SLEEPER", null, "G1",
            GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-1", "U1"), 1L
        );

        ScoredCandidate s1 = scoringEngine.score(c1, pax, req, snapshot);
        ScoredCandidate s2 = scoringEngine.score(c2, pax, req, snapshot);

        var comparator = scoringEngine.deterministicTieBreaker();
        int cmp = comparator.compare(s1, s2);
        // S1-1 is lexicographically smaller than S1-2, so s1 comes first (cmp < 0)
        assertTrue(cmp < 0);
    }
}
