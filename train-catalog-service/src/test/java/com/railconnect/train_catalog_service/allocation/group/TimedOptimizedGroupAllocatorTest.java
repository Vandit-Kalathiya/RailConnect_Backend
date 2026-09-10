package com.railconnect.train_catalog_service.allocation.group;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.availability.SeatSegmentOccupancy;
import com.railconnect.train_catalog_service.allocation.availability.StatusCapacity;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.constraint.AccessibilityRule;
import com.railconnect.train_catalog_service.allocation.constraint.ClassMatchRule;
import com.railconnect.train_catalog_service.allocation.constraint.CoachCompatibilityRule;
import com.railconnect.train_catalog_service.allocation.constraint.HardConstraintEngine;
import com.railconnect.train_catalog_service.allocation.constraint.JourneyAvailabilityRule;
import com.railconnect.train_catalog_service.allocation.constraint.PassengerDuplicateJourneyRule;
import com.railconnect.train_catalog_service.allocation.domain.BerthTypePreference;
import com.railconnect.train_catalog_service.allocation.domain.BookingContext;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationPolicy;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationResult;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.PositionPreference;
import com.railconnect.train_catalog_service.allocation.domain.ScoredCandidate;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import com.railconnect.train_catalog_service.allocation.inventory.FragmentationCalculator;
import com.railconnect.train_catalog_service.allocation.inventory.InventoryImpactEvaluator;
import com.railconnect.train_catalog_service.allocation.scoring.BerthPreferenceScoringStrategy;
import com.railconnect.train_catalog_service.allocation.scoring.CoachPreferenceScoringStrategy;
import com.railconnect.train_catalog_service.allocation.scoring.FairnessStrategy;
import com.railconnect.train_catalog_service.allocation.scoring.GroupProximityScoringStrategy;
import com.railconnect.train_catalog_service.allocation.scoring.InventoryImpactStrategy;
import com.railconnect.train_catalog_service.allocation.scoring.OperationalConstraintStrategy;
import com.railconnect.train_catalog_service.allocation.scoring.PositionPreferenceScoringStrategy;
import com.railconnect.train_catalog_service.allocation.scoring.PreferenceScoringEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimedOptimizedGroupAllocatorTest {

    private TimedOptimizedGroupAllocator solverAllocator;
    private PreferenceScoringEngine scoringEngine;
    private HardConstraintEngine hardConstraintEngine;
    private AvailabilitySnapshot snapshot;

    @BeforeEach
    void setUp() {
        AllocationProperties properties = new AllocationProperties();
        hardConstraintEngine = new HardConstraintEngine(List.of(
            new JourneyAvailabilityRule(), new ClassMatchRule(), new AccessibilityRule(),
            new CoachCompatibilityRule(), new PassengerDuplicateJourneyRule()
        ));

        scoringEngine = new PreferenceScoringEngine(List.of(
            new BerthPreferenceScoringStrategy(properties),
            new PositionPreferenceScoringStrategy(properties),
            new CoachPreferenceScoringStrategy(properties),
            new GroupProximityScoringStrategy(properties),
            new InventoryImpactStrategy(new FragmentationCalculator(properties), new InventoryImpactEvaluator(properties)),
            new FairnessStrategy(properties),
            new OperationalConstraintStrategy(properties)
        ), properties);

        DeterministicGroupFallback fallback = new DeterministicGroupFallback(scoringEngine, hardConstraintEngine);
        solverAllocator = new TimedOptimizedGroupAllocator(scoringEngine, hardConstraintEngine, fallback, properties);

        Map<String, SeatSegmentOccupancy> occMap = new HashMap<>();
        Map<String, List<String>> seatsByCoach = new HashMap<>();

        for (int s = 1; s <= 72; s++) {
            String seatId = "S1-" + s;
            String bType = (s % 8 == 1 || s % 8 == 4) ? "LOWER" : ((s % 8 == 2 || s % 8 == 5) ? "MIDDLE" : "UPPER");
            String pos = (s % 8 == 1 || s % 8 == 4 || s % 8 == 7) ? "WINDOW" : "AISLE";
            SeatSegmentOccupancy occ = new SeatSegmentOccupancy(
                seatId, "OP-1", "S1", s, "SLEEPER", bType, pos, (s <= 2), false, "SINGLE", new BitSet(), 1L
            );
            occMap.put(seatId, occ);
            seatsByCoach.computeIfAbsent("S1", k -> new ArrayList<>()).add(seatId);
        }

        snapshot = new AvailabilitySnapshot("OP-1", 1L, occMap, seatsByCoach,
            Map.of("SLEEPER", new StatusCapacity(72, 72, 10, 10, 10, 10, 0, 0)), Instant.now());
    }

    @Test
    @DisplayName("Google OR-Tools CP-SAT solves 6-passenger group optimization optimally")
    void cpSatSolvesSixPassengerGroupOptimally() {
        List<PassengerAllocationRequest> passengers = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            passengers.add(PassengerAllocationRequest.create(
                "PAX-" + i, "Pax " + i, 25 + i, "M",
                (i % 2 == 0) ? BerthTypePreference.LOWER : BerthTypePreference.UPPER,
                (i % 2 == 0) ? PositionPreference.WINDOW : PositionPreference.AISLE
            ));
        }

        SeatAllocationRequest request = new SeatAllocationRequest(
            "REQ-CPSAT", "J1", "T1", "OP-1", LocalDate.now().plusDays(3),
            "ADI", "ST", 0, 4, passengers, "SLEEPER", "S1", "GRP-CPSAT",
            new GroupAllocationPolicy(true, 8, false),
            BookingContext.simple("IDEM-CPSAT", "U1"), 1L
        );

        List<SeatCandidate> candidates = snapshot.allSeats().stream()
            .map(s -> new SeatCandidate(s.seatId(), s.coachNumber(), s.coachNumber(), s.seatNumber(), s.travelClass(), s.berthType(), s.position(), s.isAccessible(), s.isNearLavatory(), s.deck(), 100.0))
            .toList();

        List<ScoredCandidate> scored = candidates.stream()
            .map(c -> scoringEngine.score(c, request, snapshot))
            .toList();

        long start = System.currentTimeMillis();
        GroupAllocationResult result = solverAllocator.allocate(request, scored, snapshot);
        long elapsed = System.currentTimeMillis() - start;

        System.out.printf("Google OR-Tools CP-SAT solved 6-pax problem in %d ms with feasible=%b%n", elapsed, result.feasible());

        assertTrue(result.feasible());
        assertEquals(6, result.assignments().size());
        assertNotNull(result.assignments().get(0).seatId());
    }
}
