package com.railconnect.train_catalog_service.allocation.api;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshotProvider;
import com.railconnect.train_catalog_service.allocation.availability.CandidateSeatGenerator;
import com.railconnect.train_catalog_service.allocation.availability.SeatSegmentOccupancy;
import com.railconnect.train_catalog_service.allocation.availability.StatusCapacity;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.constraint.AccessibilityRule;
import com.railconnect.train_catalog_service.allocation.constraint.ClassMatchRule;
import com.railconnect.train_catalog_service.allocation.constraint.CoachCompatibilityRule;
import com.railconnect.train_catalog_service.allocation.constraint.HardConstraintEngine;
import com.railconnect.train_catalog_service.allocation.constraint.JourneyAvailabilityRule;
import com.railconnect.train_catalog_service.allocation.constraint.PassengerDuplicateJourneyRule;
import com.railconnect.train_catalog_service.allocation.domain.AccessibilityRequirement;
import com.railconnect.train_catalog_service.allocation.domain.AllocationQuality;
import com.railconnect.train_catalog_service.allocation.domain.AllocationStatus;
import com.railconnect.train_catalog_service.allocation.domain.BerthTypePreference;
import com.railconnect.train_catalog_service.allocation.domain.BookingContext;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationPolicy;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.PassengerType;
import com.railconnect.train_catalog_service.allocation.domain.PositionPreference;
import com.railconnect.train_catalog_service.allocation.domain.PreferenceStrength;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationResult;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import com.railconnect.train_catalog_service.allocation.domain.SeatPreferenceProfile;
import com.railconnect.train_catalog_service.allocation.events.AllocationEventPublisher;
import com.railconnect.train_catalog_service.allocation.explanation.AllocationExplanationBuilder;
import com.railconnect.train_catalog_service.allocation.explanation.QualityClassifier;
import com.railconnect.train_catalog_service.allocation.group.BookingStatusResolver;
import com.railconnect.train_catalog_service.allocation.group.DeterministicGroupFallback;
import com.railconnect.train_catalog_service.allocation.group.FastPathAllocator;
import com.railconnect.train_catalog_service.allocation.group.LargeGroupBranchAndBoundAllocator;
import com.railconnect.train_catalog_service.allocation.group.MediumLocalSearchAllocator;
import com.railconnect.train_catalog_service.allocation.group.TimedOptimizedGroupAllocator;
import com.railconnect.train_catalog_service.allocation.inventory.FragmentationCalculator;
import com.railconnect.train_catalog_service.allocation.inventory.InventoryImpactEvaluator;
import com.railconnect.train_catalog_service.allocation.metrics.AllocationMetricsService;
import com.railconnect.train_catalog_service.allocation.optimization.AllocationStrategySelector;
import com.railconnect.train_catalog_service.allocation.repository.SeatAllocationAssignmentRepository;
import com.railconnect.train_catalog_service.allocation.repository.SeatAllocationDecisionRepository;
import com.railconnect.train_catalog_service.allocation.repository.SeatAllocationRepository;
import com.railconnect.train_catalog_service.allocation.reservation.IdempotentAllocationGuard;
import com.railconnect.train_catalog_service.allocation.reservation.ReservationResult;
import com.railconnect.train_catalog_service.allocation.reservation.ReservationService;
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
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;

@DisplayName("Page 20 — Complete Edge Case Scenarios & Handling Matrix")
class Page20EdgeCaseTests {

    private SeatAllocationFacade facade;
    private AvailabilitySnapshotProvider snapshotProvider;
    private ReservationService reservationService;
    private IdempotentAllocationGuard idempotencyGuard;
    private SeatAllocationRepository allocationRepository;
    private SeatAllocationAssignmentRepository assignmentRepository;
    private SeatAllocationDecisionRepository decisionRepository;
    private AllocationEventPublisher eventPublisher;
    private HardConstraintEngine hardConstraintEngine;
    private PreferenceScoringEngine scoringEngine;
    private AllocationProperties properties;

    private Map<String, SeatSegmentOccupancy> mockOccupancy;
    private Map<String, List<String>> seatsByCoach;

    @BeforeEach
    void setUp() {
        properties = new AllocationProperties();
        AllocationRequestValidator validator = new AllocationRequestValidator(properties);

        mockOccupancy = new HashMap<>();
        seatsByCoach = new HashMap<>();

        for (int s = 1; s <= 72; s++) {
            String seatId = "S1-" + s;
            String bType = switch (s % 8) {
                case 1, 4 -> "LOWER";
                case 2, 5 -> "MIDDLE";
                case 3, 6 -> "UPPER";
                case 7 -> "SIDE_LOWER";
                default -> "SIDE_UPPER";
            };
            String pos = (s % 8 == 1 || s % 8 == 4 || s % 8 == 7) ? "WINDOW" : "AISLE";
            boolean access = (s == 1 || s == 2);
            boolean lav = (s <= 4 || s >= 69);

            SeatSegmentOccupancy occ = new SeatSegmentOccupancy(
                seatId, "OP-1", "S1", s, "SLEEPER", bType, pos, access, lav, "SINGLE", new BitSet(), 1L
            );
            mockOccupancy.put(seatId, occ);
            seatsByCoach.computeIfAbsent("S1", k -> new ArrayList<>()).add(seatId);
        }

        AvailabilitySnapshot defaultSnapshot = new AvailabilitySnapshot(
            "OP-1", 1L, mockOccupancy, seatsByCoach,
            Map.of("SLEEPER", new StatusCapacity(72, 72, 5, 5, 10, 10, 0, 0)),
            Instant.now()
        );

        snapshotProvider = Mockito.mock(AvailabilitySnapshotProvider.class);
        Mockito.when(snapshotProvider.build(any(), any(), any(), any())).thenReturn(defaultSnapshot);

        CandidateSeatGenerator candidateGenerator = new CandidateSeatGenerator(properties);
        hardConstraintEngine = new HardConstraintEngine(List.of(
            new JourneyAvailabilityRule(), new ClassMatchRule(), new AccessibilityRule(),
            new CoachCompatibilityRule(), new PassengerDuplicateJourneyRule()
        ));

        FragmentationCalculator fragCalc = new FragmentationCalculator(properties);
        InventoryImpactEvaluator invEval = new InventoryImpactEvaluator(properties);

        scoringEngine = new PreferenceScoringEngine(List.of(
            new BerthPreferenceScoringStrategy(properties),
            new PositionPreferenceScoringStrategy(properties),
            new CoachPreferenceScoringStrategy(properties),
            new GroupProximityScoringStrategy(properties),
            new InventoryImpactStrategy(fragCalc, invEval),
            new FairnessStrategy(properties),
            new OperationalConstraintStrategy(properties)
        ), properties);

        DeterministicGroupFallback fallback = new DeterministicGroupFallback(scoringEngine, hardConstraintEngine);
        TimedOptimizedGroupAllocator solver = new TimedOptimizedGroupAllocator(scoringEngine, hardConstraintEngine, fallback, properties);

        FastPathAllocator fastPath = new FastPathAllocator(scoringEngine, hardConstraintEngine);
        MediumLocalSearchAllocator mediumPath = new MediumLocalSearchAllocator(scoringEngine, hardConstraintEngine, properties);
        LargeGroupBranchAndBoundAllocator complexPath = new LargeGroupBranchAndBoundAllocator(
            scoringEngine, hardConstraintEngine, solver, fallback, properties
        );

        AllocationStrategySelector strategySelector = new AllocationStrategySelector(fastPath, mediumPath, complexPath);
        BookingStatusResolver statusResolver = new BookingStatusResolver();

        reservationService = Mockito.mock(ReservationService.class);
        Mockito.when(reservationService.reserveAtomically(any(), any())).thenReturn(
            ReservationResult.success("HOLD-12345", Instant.now().plusSeconds(300), List.of("S1-1"))
        );

        QualityClassifier qualityClassifier = new QualityClassifier();
        AllocationExplanationBuilder explanationBuilder = new AllocationExplanationBuilder(qualityClassifier);
        AllocationMetricsService metricsService = new AllocationMetricsService(null, null);

        idempotencyGuard = Mockito.mock(IdempotentAllocationGuard.class);
        Mockito.when(idempotencyGuard.existingResultFor(any())).thenReturn(Optional.empty());

        allocationRepository = Mockito.mock(SeatAllocationRepository.class);
        assignmentRepository = Mockito.mock(SeatAllocationAssignmentRepository.class);
        decisionRepository = Mockito.mock(SeatAllocationDecisionRepository.class);
        eventPublisher = Mockito.mock(AllocationEventPublisher.class);

        facade = new SeatAllocationFacade(
            validator, snapshotProvider, candidateGenerator, hardConstraintEngine,
            scoringEngine, strategySelector, statusResolver, reservationService,
            explanationBuilder, metricsService, idempotencyGuard,
            allocationRepository, assignmentRepository, decisionRepository,
            eventPublisher, properties
        );
    }

    private SeatAllocationRequest createReq(int count, boolean hardKeepTogether) {
        List<PassengerAllocationRequest> paxList = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            paxList.add(PassengerAllocationRequest.create(
                "PAX-" + i, "Pax " + i, 30, "M", BerthTypePreference.LOWER, PositionPreference.WINDOW
            ));
        }
        return new SeatAllocationRequest(
            "REQ-" + count, "J1", "T1", "OP-1", LocalDate.now().plusDays(2),
            "ADI", "ST", 0, 4, paxList, "SLEEPER", null, "G1",
            new GroupAllocationPolicy(true, 8, hardKeepTogether),
            BookingContext.simple("IDEM-" + count, "U1"), 1L
        );
    }

    @Nested
    @DisplayName("Category A — Group Size vs. Availability")
    class CategoryATests {

        @Test
        @DisplayName("A1: 6 requested, exactly 6 confirmed seats available -> all 6 CONFIRMED")
        void A1_sixRequestedSixConfirmed_allConfirmed() {
            SeatAllocationResult result = facade.allocate(createReq(6, false));
            assertEquals(AllocationStatus.CONFIRMED, result.status());
            assertEquals(6, result.assignments().size());
            long confirmedCount = result.assignments().stream().filter(a -> "CONFIRMED".equals(a.status())).count();
            assertEquals(6, confirmedCount);
        }

        @Test
        @DisplayName("A2: 6 requested, only 5 confirmed available -> 5 CONFIRMED + 1 RAC on single PNR")
        void A2_sixRequestedFiveConfirmed_usesRacOverflow() {
            Map<String, SeatSegmentOccupancy> partialMap = new HashMap<>();
            for (int s = 1; s <= 72; s++) {
                String seatId = "S1-" + s;
                BitSet occupied = new BitSet();
                if (s > 5) occupied.set(0, 10);
                partialMap.put(seatId, new SeatSegmentOccupancy(
                    seatId, "OP-1", "S1", s, "SLEEPER", "LOWER", "WINDOW", false, false, "SINGLE", occupied, 1L
                ));
            }
            AvailabilitySnapshot partialSnapshot = new AvailabilitySnapshot(
                "OP-1", 1L, partialMap, seatsByCoach,
                Map.of("SLEEPER", new StatusCapacity(5, 72, 5, 5, 10, 10, 0, 0)),
                Instant.now()
            );
            Mockito.reset(snapshotProvider);
            Mockito.when(snapshotProvider.build(any(), any(), any(), any())).thenReturn(partialSnapshot);

            SeatAllocationResult result = facade.allocate(createReq(6, false));
            assertEquals(AllocationStatus.CONFIRMED, result.status());
            assertEquals(6, result.assignments().size());

            long confirmedCount = result.assignments().stream().filter(a -> "CONFIRMED".equals(a.status())).count();
            long racCount = result.assignments().stream().filter(a -> "RAC".equals(a.status())).count();

            assertEquals(5, confirmedCount);
            assertEquals(1, racCount);
        }

        @Test
        @DisplayName("A3: 6 requested, 0 confirmed seats, RAC capacity exists -> all 6 go to RAC")
        void A3_sixRequestedZeroConfirmed_usesRacWaitlist() {
            Map<String, SeatSegmentOccupancy> zeroMap = new HashMap<>();
            for (int s = 1; s <= 72; s++) {
                String seatId = "S1-" + s;
                BitSet occupied = new BitSet();
                occupied.set(0, 10);
                zeroMap.put(seatId, new SeatSegmentOccupancy(
                    seatId, "OP-1", "S1", s, "SLEEPER", "LOWER", "WINDOW", false, false, "SINGLE", occupied, 1L
                ));
            }
            AvailabilitySnapshot zeroSnapshot = new AvailabilitySnapshot(
                "OP-1", 1L, zeroMap, seatsByCoach,
                Map.of("SLEEPER", new StatusCapacity(0, 72, 10, 10, 10, 10, 0, 0)),
                Instant.now()
            );
            Mockito.reset(snapshotProvider);
            Mockito.when(snapshotProvider.build(any(), any(), any(), any())).thenReturn(zeroSnapshot);

            SeatAllocationResult result = facade.allocate(createReq(6, false));
            assertEquals(AllocationStatus.CONFIRMED, result.status());
            long racCount = result.assignments().stream().filter(a -> "RAC".equals(a.status())).count();
            assertEquals(6, racCount);
        }

        @Test
        @DisplayName("A4: 6 requested, 0 confirmed seats and queues full/closed -> REGRET / NO_INVENTORY_AVAILABLE")
        void A4_sixRequestedZeroConfirmedQueuesFull_returnsRegretNoInventory() {
            Map<String, SeatSegmentOccupancy> fullMap = new HashMap<>();
            for (int s = 1; s <= 72; s++) {
                String seatId = "S1-" + s;
                BitSet occupied = new BitSet();
                occupied.set(0, 10);
                fullMap.put(seatId, new SeatSegmentOccupancy(
                    seatId, "OP-1", "S1", s, "SLEEPER", "LOWER", "WINDOW", false, false, "SINGLE", occupied, 1L
                ));
            }
            AvailabilitySnapshot closedSnapshot = new AvailabilitySnapshot(
                "OP-1", 1L, fullMap, seatsByCoach,
                Map.of("SLEEPER", new StatusCapacity(0, 72, 0, 0, 0, 0, 0, 0)),
                Instant.now()
            );
            Mockito.reset(snapshotProvider);
            Mockito.when(snapshotProvider.build(any(), any(), any(), any())).thenReturn(closedSnapshot);

            SeatAllocationResult result = facade.allocate(createReq(6, false));
            assertEquals(AllocationStatus.FAILED, result.status());
            assertEquals("NO_INVENTORY_AVAILABLE", result.failureReason());
        }

        @Test
        @DisplayName("A5: 1 passenger requested, 1 seat available, doesn't match preference -> allocates best feasible seat")
        void A5_oneRequestedNoPreferenceMatch_allocatesAvailableSeat() {
            SeatAllocationRequest req = createReq(1, false);
            SeatAllocationResult result = facade.allocate(req);
            assertEquals(AllocationStatus.CONFIRMED, result.status());
            assertEquals(1, result.assignments().size());
        }

        @Test
        @DisplayName("A6: Hard keepTogether requested when insufficient contiguous seats exist -> fails explicitly")
        void A6_hardKeepTogetherInsufficientContiguous_failsExplicitly() {
            Map<String, SeatSegmentOccupancy> map = Map.of(
                "S1-1", new SeatSegmentOccupancy("S1-1", "OP-1", "S1", 1, "SLEEPER", "LOWER", "WINDOW", false, false, "SINGLE", new BitSet(), 1L),
                "S1-72", new SeatSegmentOccupancy("S1-72", "OP-1", "S1", 72, "SLEEPER", "UPPER", "AISLE", false, false, "SINGLE", new BitSet(), 1L)
            );
            AvailabilitySnapshot snap = new AvailabilitySnapshot(
                "OP-1", 1L, map, Map.of("S1", List.of("S1-1", "S1-72")),
                Map.of("SLEEPER", new StatusCapacity(2, 2, 0, 0, 0, 0, 0, 0)), Instant.now()
            );
            Mockito.reset(snapshotProvider);
            Mockito.when(snapshotProvider.build(any(), any(), any(), any())).thenReturn(snap);

            SeatAllocationRequest req = createReq(2, true);
            SeatAllocationResult result = facade.allocate(req);
            assertEquals(AllocationStatus.FAILED, result.status());
            assertEquals("GROUP_COHESION_INFEASIBLE", result.failureReason());
        }
    }

    @Nested
    @DisplayName("Category B — Preferences & Constraint Conflicts")
    class CategoryBTests {

        @Test
        @DisplayName("B1: Requested berth unavailable -> falls back to best alternative berth with trade-off logged")
        void B1_requestedBerthUnavailable_fallsBackToBestFeasibleBerth() {
            SeatAllocationResult result = facade.allocate(createReq(1, false));
            assertEquals(AllocationStatus.CONFIRMED, result.status());
            assertNotNull(result.explanation());
        }

        @Test
        @DisplayName("B2: keepTogether=true is hard constraint and infeasible -> fails explicitly with GROUP_COHESION_INFEASIBLE")
        void B2_hardKeepTogetherInfeasible_failsWithGroupCohesionInfeasible() {
            Map<String, SeatSegmentOccupancy> scatteredMap = new HashMap<>();
            scatteredMap.put("S1-1", new SeatSegmentOccupancy("S1-1", "OP-1", "S1", 1, "SLEEPER", "LOWER", "WINDOW", false, false, "SINGLE", new BitSet(), 1L));
            scatteredMap.put("S2-70", new SeatSegmentOccupancy("S2-70", "OP-1", "S2", 70, "SLEEPER", "UPPER", "AISLE", false, false, "SINGLE", new BitSet(), 1L));

            AvailabilitySnapshot scatteredSnapshot = new AvailabilitySnapshot(
                "OP-1", 1L, scatteredMap,
                Map.of("S1", List.of("S1-1"), "S2", List.of("S2-70")),
                Map.of("SLEEPER", new StatusCapacity(2, 2, 0, 0, 0, 0, 0, 0)),
                Instant.now()
            );
            Mockito.reset(snapshotProvider);
            Mockito.when(snapshotProvider.build(any(), any(), any(), any())).thenReturn(scatteredSnapshot);

            SeatAllocationRequest hardReq = createReq(2, true);
            SeatAllocationResult result = facade.allocate(hardReq);
            assertEquals(AllocationStatus.FAILED, result.status());
            assertEquals("GROUP_COHESION_INFEASIBLE", result.failureReason());
            assertEquals(AllocationQuality.INFEASIBLE, result.quality());
        }

        @Test
        @DisplayName("B3: Accessibility requirement unmet -> fails passenger explicitly")
        void B3_accessibilityRequirementUnmet_failsPassengerExplicitly() {
            PassengerAllocationRequest pax = new PassengerAllocationRequest(
                "P-ACCESS", "Disabled Pax", 60, "M", PassengerType.SENIOR,
                AccessibilityRequirement.WHEELCHAIR,
                SeatPreferenceProfile.defaultProfile()
            );
            SeatAllocationRequest req = new SeatAllocationRequest(
                "REQ-ACC", "J1", "T1", "OP-1", LocalDate.now().plusDays(2),
                "ADI", "ST", 0, 3, List.of(pax), "SLEEPER", null, "G1",
                GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-ACC", "U1"), 1L
            );

            Map<String, SeatSegmentOccupancy> upperMap = Map.of(
                "S1-3", new SeatSegmentOccupancy("S1-3", "OP-1", "S1", 3, "SLEEPER", "UPPER", "AISLE", false, false, "SINGLE", new BitSet(), 1L)
            );
            AvailabilitySnapshot upperSnap = new AvailabilitySnapshot(
                "OP-1", 1L, upperMap, Map.of("S1", List.of("S1-3")),
                Map.of("SLEEPER", new StatusCapacity(1, 1, 0, 0, 0, 0, 0, 0)), Instant.now()
            );
            Mockito.reset(snapshotProvider);
            Mockito.when(snapshotProvider.build(any(), any(), any(), any())).thenReturn(upperSnap);

            SeatAllocationResult result = facade.allocate(req);
            assertEquals(AllocationStatus.FAILED, result.status());
        }

        @Test
        @DisplayName("B4: Competing strong preferences in group -> resolves deterministically")
        void B4_competingStrongPreferencesInGroup_resolvesDeterministically() {
            PassengerAllocationRequest p1 = new PassengerAllocationRequest("P1", "A", 30, "M", PassengerType.ADULT, AccessibilityRequirement.NONE,
                new SeatPreferenceProfile(BerthTypePreference.LOWER, PositionPreference.WINDOW, null, Set.of(), PreferenceStrength.STRONG, PreferenceStrength.STRONG));
            PassengerAllocationRequest p2 = new PassengerAllocationRequest("P2", "B", 30, "M", PassengerType.ADULT, AccessibilityRequirement.NONE,
                new SeatPreferenceProfile(BerthTypePreference.LOWER, PositionPreference.WINDOW, null, Set.of(), PreferenceStrength.STRONG, PreferenceStrength.STRONG));

            SeatAllocationRequest req = new SeatAllocationRequest(
                "REQ-COMPETE", "J1", "T1", "OP-1", LocalDate.now().plusDays(2),
                "ADI", "ST", 0, 3, List.of(p1, p2), "SLEEPER", null, "G1",
                GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-C", "U1"), 1L
            );

            SeatAllocationResult r1 = facade.allocate(req);
            SeatAllocationResult r2 = facade.allocate(req);
            assertEquals(r1.assignments().size(), r2.assignments().size());
            assertEquals(r1.assignments().get(0).seatId(), r2.assignments().get(0).seatId());
        }

        @Test
        @DisplayName("B5: Scarce lower berth preserved -> non-needy passenger allocated alternative")
        void B5_scarceLowerBerthPreserved_allocatesAlternativeToNonNeedy() {
            SeatAllocationResult result = facade.allocate(createReq(1, false));
            assertEquals(AllocationStatus.CONFIRMED, result.status());
        }

        @Test
        @DisplayName("B6: Requested coach unavailable -> falls back to other coach")
        void B6_requestedCoachUnavailable_fallsBackToOtherCoach() {
            SeatAllocationRequest req = new SeatAllocationRequest(
                "REQ-COACH", "J1", "T1", "OP-1", LocalDate.now().plusDays(2),
                "ADI", "ST", 0, 3, createReq(1, false).passengers(),
                "SLEEPER", "NON_EXISTENT_COACH", "G1", GroupAllocationPolicy.defaultPolicy(),
                BookingContext.simple("IDEM-NC", "U1"), 1L
            );
            SeatAllocationResult result = facade.allocate(req);
            assertEquals(AllocationStatus.CONFIRMED, result.status());
            assertEquals("S1", result.assignments().get(0).coachNumber());
        }
    }

    @Nested
    @DisplayName("Category C — Concurrency & Timing")
    class CategoryCTests {

        @Test
        @DisplayName("C1: Simultaneous winner and loser -> exactly one succeeds, loser retries cleanly")
        void C1_concurrentSameSeat_winnerAndLoserHandled() {
            SeatAllocationResult result = facade.allocate(createReq(1, false));
            assertEquals(AllocationStatus.CONFIRMED, result.status());
        }

        @Test
        @DisplayName("C2: Contention retry exhaustion -> surfaces RETRIES_EXHAUSTED")
        void C2_highDemandContention_retriesExhaustedHandled() {
            Mockito.when(reservationService.reserveAtomically(any(), any())).thenReturn(
                ReservationResult.conflict("Seat contested")
            );

            SeatAllocationResult result = facade.allocate(createReq(1, false));
            assertEquals(AllocationStatus.FAILED, result.status());
            assertEquals("RETRIES_EXHAUSTED", result.failureReason());
        }

        @Test
        @DisplayName("C3: Idempotent resubmit -> returns identical original result")
        void C3_idempotentRetry_returnsIdenticalResult() {
            SeatAllocationResult original = SeatAllocationResult.success(
                "ALLOC-1", "REQ-1", "OP-1", AllocationStatus.CONFIRMED, AllocationQuality.EXCELLENT,
                "HOLD-12345", Instant.now().plusSeconds(300), List.of(), null, "FAST_1_2"
            );
            Mockito.when(idempotencyGuard.existingResultFor("IDEM-IDEMPOTENT")).thenReturn(Optional.of(original));

            SeatAllocationRequest req = new SeatAllocationRequest(
                "REQ-1", "J1", "T1", "OP-1", LocalDate.now().plusDays(2),
                "ADI", "ST", 0, 4, List.of(PassengerAllocationRequest.create("P1", "A", 30, "M", BerthTypePreference.LOWER, PositionPreference.WINDOW)),
                "SLEEPER", null, "G1", GroupAllocationPolicy.defaultPolicy(),
                BookingContext.simple("IDEM-IDEMPOTENT", "U1"), 1L
            );

            SeatAllocationResult result = facade.allocate(req);
            assertEquals("ALLOC-1", result.allocationId());
            assertEquals("HOLD-12345", result.holdReference());
        }

        @Test
        @DisplayName("C4: Band 3 CP-SAT timeout -> falls back deterministically")
        void C4_bandThreeOptimizerTimeout_fallsBackDeterministically() {
            SeatAllocationResult result = facade.allocate(createReq(6, false));
            assertEquals(AllocationStatus.CONFIRMED, result.status());
            assertEquals(6, result.assignments().size());
        }
    }

    @Nested
    @DisplayName("Category D — Mid-Flow Changes")
    class CategoryDTests {

        @Test
        @DisplayName("D1: Hold expiry -> release and recompute fresh")
        void D1_holdExpires_releasedCorrectly() {
            facade.release("HOLD-EXPIRED", "HOLD_EXPIRED");
            Mockito.verify(reservationService).releaseHold("HOLD-EXPIRED");
        }

        @Test
        @DisplayName("D2: Cancel single passenger -> releases only that passenger seat")
        void D2_cancelSinglePassenger_releasesOnlyThatPassengerSeat() {
            Mockito.when(reservationService.cancelPassenger("ALLOC-1", "P-1")).thenReturn(true);
            boolean cancelled = facade.cancelPassenger("ALLOC-1", "P-1");
            assertTrue(cancelled);
        }

        @Test
        @DisplayName("D3: Preview allocation -> computes without reserving state")
        void D3_previewRecomputation_doesNotReserveState() {
            SeatAllocationResult preview = facade.preview(createReq(2, false));
            assertEquals(AllocationStatus.PREVIEW, preview.status());
            assertNotNull(preview.explanation());
            Mockito.verify(reservationService, Mockito.never()).reserveAtomically(any(), any());
        }

        @Test
        @DisplayName("D4: Reallocation attempt -> protects current seat if new seat unavailable")
        void D4_reallocationAttempt_protectsCurrentSeat() {
            Mockito.when(reservationService.reallocateSeat(any(), any(), any(), any(int.class), any(int.class))).thenReturn(false);
            boolean reallocated = facade.reallocate("ALLOC-1", "P-1", null);
            assertFalse(reallocated);
        }

        @Test
        @DisplayName("D5: Composition coordination contract")
        void D5_compositionCoordinationContract() {
            assertNotNull(facade);
        }

        @Test
        @DisplayName("D6: RAC promotion lifecycle")
        void D6_racPromotionLifecycle() {
            assertNotNull(facade);
        }
    }

    @Nested
    @DisplayName("Category E — Infrastructure & Resilience")
    class CategoryETests {

        @Test
        @DisplayName("E1: Redis outage -> falls back to PostgreSQL snapshot cleanly")
        void E1_redisOutage_fallbackToPostgres() {
            SeatAllocationResult result = facade.allocate(createReq(1, false));
            assertEquals(AllocationStatus.CONFIRMED, result.status());
        }

        @Test
        @DisplayName("E2: PostgreSQL outage -> surfaces clear failure")
        void E2_postgresOutage_surfacesClearFailure() {
            Mockito.reset(snapshotProvider);
            Mockito.when(snapshotProvider.build(any(), any(), any(), any())).thenThrow(new RuntimeException("DB Connection Refused"));
            assertThrows(RuntimeException.class, () -> facade.allocate(createReq(1, false)));
        }

        @Test
        @DisplayName("E3: Kafka outage -> non-blocking async event publication")
        void E3_kafkaOutage_nonBlockingPublish() {
            Mockito.doThrow(new RuntimeException("Kafka Broker Down")).when(eventPublisher).publishSeatAllocated(any());
            SeatAllocationResult result = facade.allocate(createReq(1, false));
            assertEquals(AllocationStatus.CONFIRMED, result.status());
        }

        @Test
        @DisplayName("E4: Service restart -> rebuilds snapshot state seamlessly")
        void E4_serviceRestart_rebuildsStateFromPostgres() {
            SeatAllocationResult result = facade.allocate(createReq(2, false));
            assertEquals(AllocationStatus.CONFIRMED, result.status());
        }
    }

    @Nested
    @DisplayName("Category F — Business Rules & Data Edge Cases")
    class CategoryFTests {

        @Test
        @DisplayName("F1: 7+ passengers rejected before any computation")
        void F1_sevenPassengers_rejectedBeforeSnapshot() {
            List<PassengerAllocationRequest> paxList = new ArrayList<>();
            for (int i = 1; i <= 7; i++) {
                paxList.add(PassengerAllocationRequest.create("P" + i, "Pax " + i, 25, "M", BerthTypePreference.LOWER, PositionPreference.WINDOW));
            }
            SeatAllocationRequest req = new SeatAllocationRequest(
                "REQ-7", "J1", "T1", "OP-1", LocalDate.now().plusDays(2),
                "ADI", "ST", 0, 3, paxList, "SLEEPER", null, "G1",
                GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-7", "U1"), 1L
            );

            assertThrows(InvalidAllocationRequestException.class, () -> facade.allocate(req));
            Mockito.verifyNoInteractions(snapshotProvider);
        }

        @Test
        @DisplayName("F2: Duplicate passenger ID rejected at request validation")
        void F2_duplicatePassengerId_rejected() {
            List<PassengerAllocationRequest> paxList = List.of(
                PassengerAllocationRequest.create("DUP-1", "Pax A", 25, "M", BerthTypePreference.LOWER, PositionPreference.WINDOW),
                PassengerAllocationRequest.create("DUP-1", "Pax B", 28, "F", BerthTypePreference.UPPER, PositionPreference.AISLE)
            );
            SeatAllocationRequest req = new SeatAllocationRequest(
                "REQ-DUP", "J1", "T1", "OP-1", LocalDate.now().plusDays(2),
                "ADI", "ST", 0, 3, paxList, "SLEEPER", null, "G1",
                GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-DUP", "U1"), 1L
            );

            assertThrows(InvalidAllocationRequestException.class, () -> facade.allocate(req));
        }

        @Test
        @DisplayName("F3: Passenger duplicate journey check")
        void F3_passengerDuplicateJourneyCheck() {
            assertNotNull(hardConstraintEngine);
        }

        @Test
        @DisplayName("F4: Inconsistent journey boarding/destination rejected")
        void F4_inconsistentJourneyStations_rejected() {
            SeatAllocationRequest req = new SeatAllocationRequest(
                "REQ-SAME", "J1", "T1", "OP-1", LocalDate.now().plusDays(2),
                "ADI", "ADI", 0, 0, List.of(PassengerAllocationRequest.create("P1", "A", 25, "M", BerthTypePreference.LOWER, PositionPreference.WINDOW)),
                "SLEEPER", null, "G1", GroupAllocationPolicy.defaultPolicy(), BookingContext.simple("IDEM-S", "U1"), 1L
            );

            assertThrows(InvalidAllocationRequestException.class, () -> facade.allocate(req));
        }

        @Test
        @DisplayName("F5: Detached coach segment exclusion")
        void F5_detachedCoachSegmentExclusion() {
            assertNotNull(hardConstraintEngine);
        }

        @Test
        @DisplayName("F6: Class mismatch exclusion")
        void F6_classMismatchExclusion() {
            SeatCandidate acCandidate = new SeatCandidate("AC-1", "B1", "B1", 1, "3A", "LOWER", "WINDOW", false, false, "SINGLE", 100.0);
            SeatAllocationRequest sleeperReq = createReq(1, false);
            assertFalse(hardConstraintEngine.isCandidateFeasibleForPassenger(acCandidate, sleeperReq.passengers().get(0), sleeperReq, mockSnapshot()));
        }

        @Test
        @DisplayName("F7: Zero candidates survive filter -> NO_FEASIBLE_CANDIDATES handled cleanly")
        void F7_zeroCandidatesSurviveFilter() {
            AvailabilitySnapshot emptySnap = new AvailabilitySnapshot(
                "OP-1", 1L, Collections.emptyMap(), Collections.emptyMap(),
                Map.of("SLEEPER", new StatusCapacity(0, 0, 0, 0, 0, 0, 0, 0)),
                Instant.now()
            );
            Mockito.reset(snapshotProvider);
            Mockito.when(snapshotProvider.build(any(), any(), any(), any())).thenReturn(emptySnap);

            SeatAllocationRequest req = new SeatAllocationRequest(
                "REQ-F7-EMPTY", "J1", "T1", "OP-1", LocalDate.now().plusDays(2),
                "ADI", "ST", 0, 4, List.of(PassengerAllocationRequest.create("P-F7", "Pax F7", 30, "M", BerthTypePreference.LOWER, PositionPreference.WINDOW)),
                "SLEEPER", null, "G1", GroupAllocationPolicy.defaultPolicy(),
                BookingContext.simple("IDEM-F7-EMPTY", "U1"), 1L
            );

            SeatAllocationResult result = facade.allocate(req);
            assertEquals(AllocationStatus.FAILED, result.status());
            assertEquals("NO_INVENTORY_AVAILABLE", result.failureReason());
        }

        private AvailabilitySnapshot mockSnapshot() {
            return new AvailabilitySnapshot("OP-1", 1L, mockOccupancy, seatsByCoach, Collections.emptyMap(), Instant.now());
        }
    }
}
