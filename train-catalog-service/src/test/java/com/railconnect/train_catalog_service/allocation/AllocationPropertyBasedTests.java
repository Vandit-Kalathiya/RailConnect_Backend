package com.railconnect.train_catalog_service.allocation;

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
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationAssignment;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.PositionPreference;
import com.railconnect.train_catalog_service.allocation.domain.ScoredCandidate;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import com.railconnect.train_catalog_service.allocation.group.FastPathAllocator;
import com.railconnect.train_catalog_service.allocation.group.LargeGroupBranchAndBoundAllocator;
import com.railconnect.train_catalog_service.allocation.group.MediumLocalSearchAllocator;
import com.railconnect.train_catalog_service.allocation.group.DeterministicGroupFallback;
import com.railconnect.train_catalog_service.allocation.group.TimedOptimizedGroupAllocator;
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
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class AllocationPropertyBasedTests {

    private final AllocationProperties properties = new AllocationProperties();
    private final HardConstraintEngine hardConstraintEngine = new HardConstraintEngine(List.of(
        new JourneyAvailabilityRule(), new ClassMatchRule(), new AccessibilityRule(),
        new CoachCompatibilityRule(), new PassengerDuplicateJourneyRule()
    ));

    private final PreferenceScoringEngine scoringEngine = new PreferenceScoringEngine(List.of(
        new BerthPreferenceScoringStrategy(properties),
        new PositionPreferenceScoringStrategy(properties),
        new CoachPreferenceScoringStrategy(properties),
        new GroupProximityScoringStrategy(properties),
        new InventoryImpactStrategy(new FragmentationCalculator(properties), new InventoryImpactEvaluator(properties)),
        new FairnessStrategy(properties),
        new OperationalConstraintStrategy(properties)
    ), properties);

    private final FastPathAllocator fastPath = new FastPathAllocator(scoringEngine, hardConstraintEngine);
    private final MediumLocalSearchAllocator mediumPath = new MediumLocalSearchAllocator(scoringEngine, hardConstraintEngine, properties);
    private final DeterministicGroupFallback fallback = new DeterministicGroupFallback(scoringEngine, hardConstraintEngine);
    private final TimedOptimizedGroupAllocator solver = new TimedOptimizedGroupAllocator(scoringEngine, hardConstraintEngine, fallback, properties);
    private final LargeGroupBranchAndBoundAllocator complexPath = new LargeGroupBranchAndBoundAllocator(
        scoringEngine, hardConstraintEngine, solver, fallback, properties
    );

    @Provide
    Arbitrary<SeatAllocationRequest> validRequests() {
        return Arbitraries.integers().between(1, 6).flatMap(paxCount -> {
            List<PassengerAllocationRequest> paxList = new ArrayList<>();
            for (int i = 1; i <= paxCount; i++) {
                paxList.add(PassengerAllocationRequest.create(
                    "PAX-" + i, "Passenger " + i, 20 + i * 5, "M",
                    (i % 2 == 0) ? BerthTypePreference.LOWER : BerthTypePreference.UPPER,
                    (i % 2 == 0) ? PositionPreference.WINDOW : PositionPreference.AISLE
                ));
            }
            return Arbitraries.just(new SeatAllocationRequest(
                "REQ-" + paxCount, "JOURNEY-1", "TRAIN-1", "OP-1", LocalDate.now().plusDays(5),
                "ADI", "ST", 0, 4, paxList, "SLEEPER", "S1", "GRP-1",
                GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-PROP", "U1"), 1L
            ));
        });
    }

    private AvailabilitySnapshot createSnapshot() {
        Map<String, SeatSegmentOccupancy> occMap = new HashMap<>();
        Map<String, List<String>> seatsByCoach = new HashMap<>();
        for (int s = 1; s <= 72; s++) {
            String seatId = "S1-" + s;
            String bType = (s % 8 == 1 || s % 8 == 4) ? "LOWER" : "UPPER";
            String pos = (s % 8 == 1 || s % 8 == 4) ? "WINDOW" : "AISLE";
            SeatSegmentOccupancy occ = new SeatSegmentOccupancy(
                seatId, "OP-1", "S1", s, "SLEEPER", bType, pos, (s <= 2), false, "SINGLE", new BitSet(), 1L
            );
            occMap.put(seatId, occ);
            seatsByCoach.computeIfAbsent("S1", k -> new ArrayList<>()).add(seatId);
        }
        return new AvailabilitySnapshot("OP-1", 1L, occMap, seatsByCoach,
            Map.of("SLEEPER", new StatusCapacity(72, 72, 10, 10, 10, 10, 0, 0)), Instant.now());
    }

    @Property
    void property_noTwoPassengersAssignedSameSeat(@ForAll("validRequests") SeatAllocationRequest request) {
        AvailabilitySnapshot snapshot = createSnapshot();
        List<SeatCandidate> candidates = snapshot.allSeats().stream()
            .map(s -> new SeatCandidate(s.seatId(), s.coachNumber(), s.coachNumber(), s.seatNumber(), s.travelClass(), s.berthType(), s.position(), s.isAccessible(), s.isNearLavatory(), s.deck(), 100.0))
            .toList();

        List<ScoredCandidate> scored = candidates.stream()
            .map(c -> scoringEngine.score(c, request, snapshot))
            .toList();

        int paxCount = request.passengers().size();
        GroupAllocationResult result = switch (paxCount) {
            case 1, 2 -> fastPath.allocate(request, scored, snapshot);
            case 3, 4 -> mediumPath.allocate(request, scored, snapshot);
            default -> complexPath.allocate(request, scored, snapshot);
        };

        if (result.feasible() && result.assignments() != null) {
            Set<String> assignedSeats = new HashSet<>();
            for (PassengerAllocationAssignment a : result.assignments()) {
                if ("CONFIRMED".equalsIgnoreCase(a.status()) && a.seatId() != null) {
                    boolean isUnique = assignedSeats.add(a.seatId());
                    assert isUnique : "Duplicate seat assigned to two passengers: " + a.seatId();
                }
            }
        }
    }

    @Property
    void property_deterministicExecution(@ForAll("validRequests") SeatAllocationRequest request) {
        AvailabilitySnapshot snapshot = createSnapshot();
        List<SeatCandidate> candidates = snapshot.allSeats().stream()
            .map(s -> new SeatCandidate(s.seatId(), s.coachNumber(), s.coachNumber(), s.seatNumber(), s.travelClass(), s.berthType(), s.position(), s.isAccessible(), s.isNearLavatory(), s.deck(), 100.0))
            .toList();

        List<ScoredCandidate> scored = candidates.stream()
            .map(c -> scoringEngine.score(c, request, snapshot))
            .toList();

        int paxCount = request.passengers().size();
        GroupAllocationResult r1 = (paxCount <= 2) ? fastPath.allocate(request, scored, snapshot)
            : (paxCount <= 4 ? mediumPath.allocate(request, scored, snapshot) : complexPath.allocate(request, scored, snapshot));

        GroupAllocationResult r2 = (paxCount <= 2) ? fastPath.allocate(request, scored, snapshot)
            : (paxCount <= 4 ? mediumPath.allocate(request, scored, snapshot) : complexPath.allocate(request, scored, snapshot));

        assert r1.totalScore() == r2.totalScore() : "Non-deterministic score across identical runs";
        assert r1.assignments().size() == r2.assignments().size();
    }
}
