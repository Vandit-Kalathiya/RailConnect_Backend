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
import com.railconnect.train_catalog_service.allocation.domain.AllocationQuality;
import com.railconnect.train_catalog_service.allocation.domain.AllocationStatus;
import com.railconnect.train_catalog_service.allocation.domain.BerthTypePreference;
import com.railconnect.train_catalog_service.allocation.domain.BookingContext;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationPolicy;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.PositionPreference;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationResult;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;

class AllocationScenarioTests {

    private SeatAllocationFacade facade;
    private AvailabilitySnapshotProvider snapshotProvider;
    private ReservationService reservationService;
    private IdempotentAllocationGuard idempotencyGuard;
    private SeatAllocationRepository allocationRepository;
    private SeatAllocationAssignmentRepository assignmentRepository;
    private SeatAllocationDecisionRepository decisionRepository;
    private AllocationEventPublisher eventPublisher;

    private Map<String, SeatSegmentOccupancy> mockOccupancy;
    private AvailabilitySnapshot mockSnapshot;

    @BeforeEach
    void setUp() {
        AllocationProperties properties = new AllocationProperties();
        AllocationRequestValidator validator = new AllocationRequestValidator(properties);

        // Realistic Train Layout Setup: 2 coaches S1, S2 with 72 seats each
        mockOccupancy = new HashMap<>();
        Map<String, List<String>> seatsByCoach = new HashMap<>();

        for (String coach : List.of("S1", "S2")) {
            List<String> coachSeats = new ArrayList<>();
            for (int s = 1; s <= 72; s++) {
                String seatId = coach + "-" + s;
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
                    seatId, "OP-100", coach, s, "SLEEPER", bType, pos, access, lav, "SINGLE", new BitSet(), 1L
                );
                mockOccupancy.put(seatId, occ);
                coachSeats.add(seatId);
            }
            seatsByCoach.put(coach, coachSeats);
        }

        Map<String, StatusCapacity> capacityMap = Map.of(
            "SLEEPER", new StatusCapacity(144, 144, 10, 10, 20, 20, 0, 0)
        );
        mockSnapshot = new AvailabilitySnapshot("OP-100", 1L, mockOccupancy, seatsByCoach, capacityMap, Instant.now());

        snapshotProvider = Mockito.mock(AvailabilitySnapshotProvider.class);
        Mockito.when(snapshotProvider.build(any(), any(), any(), any())).thenReturn(mockSnapshot);

        CandidateSeatGenerator candidateGenerator = new CandidateSeatGenerator(properties);
        HardConstraintEngine hardConstraintEngine = new HardConstraintEngine(List.of(
            new JourneyAvailabilityRule(), new ClassMatchRule(), new AccessibilityRule(),
            new CoachCompatibilityRule(), new PassengerDuplicateJourneyRule()
        ));

        FragmentationCalculator fragCalc = new FragmentationCalculator(properties);
        InventoryImpactEvaluator invEval = new InventoryImpactEvaluator(properties);

        PreferenceScoringEngine scoringEngine = new PreferenceScoringEngine(List.of(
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

    private SeatAllocationRequest buildRequest(int paxCount, String preferredCoach, boolean hardKeepTogether) {
        List<PassengerAllocationRequest> passengers = new ArrayList<>();
        for (int i = 1; i <= paxCount; i++) {
            passengers.add(PassengerAllocationRequest.create(
                "PAX-" + i, "Passenger " + i, 28, "M", BerthTypePreference.LOWER, PositionPreference.WINDOW
            ));
        }
        return new SeatAllocationRequest(
            "REQ-" + paxCount, "J-1", "T-1", "OP-100", LocalDate.now().plusDays(3),
            "ADI", "ST", 0, 4, passengers, "SLEEPER", preferredCoach, "G-1",
            new GroupAllocationPolicy(true, 6, hardKeepTogether),
            BookingContext.simple("IDEM-" + paxCount, "USER-1"), 1L
        );
    }

    @Nested
    @DisplayName("Mock-First Orchestration Vertical Flow Scenarios")
    class VerticalFlowScenarios {

        @Test
        @DisplayName("Solo passenger gets best feasible seat via FastPathAllocator")
        void soloPassengerGetsBestFeasibleSeat() {
            SeatAllocationRequest req = buildRequest(1, "S1", false);
            SeatAllocationResult result = facade.allocate(req);

            assertEquals(AllocationStatus.CONFIRMED, result.status());
            assertEquals("FAST_1_2", result.strategyUsed());
            assertEquals(1, result.assignments().size());
            assertNotNull(result.explanation());
            assertTrue(result.explanation().perPassenger().get(0).reasons().size() > 0);
        }

        @Test
        @DisplayName("Couple gets cohesive pair assignment via FastPathAllocator without heavy search")
        void coupleGetsBestCohesivePairWithoutHeavyOptimization() {
            SeatAllocationRequest req = buildRequest(2, "S1", false);
            SeatAllocationResult result = facade.allocate(req);

            assertEquals(AllocationStatus.CONFIRMED, result.status());
            assertEquals("FAST_1_2", result.strategyUsed());
            assertEquals(2, result.assignments().size());
        }

        @Test
        @DisplayName("3-passenger family uses MediumLocalSearchAllocator")
        void threePassengerFamilyUsesMediumBand() {
            SeatAllocationRequest req = buildRequest(3, "S1", false);
            SeatAllocationResult result = facade.allocate(req);

            assertEquals(AllocationStatus.CONFIRMED, result.status());
            assertEquals("MEDIUM_3_4", result.strategyUsed());
            assertEquals(3, result.assignments().size());
        }

        @Test
        @DisplayName("4-passenger family uses MediumLocalSearchAllocator")
        void fourPassengerFamilyUsesMediumBand() {
            SeatAllocationRequest req = buildRequest(4, "S1", false);
            SeatAllocationResult result = facade.allocate(req);

            assertEquals(AllocationStatus.CONFIRMED, result.status());
            assertEquals("MEDIUM_3_4", result.strategyUsed());
            assertEquals(4, result.assignments().size());
        }

        @Test
        @DisplayName("5-passenger group uses LargeGroupBranchAndBoundAllocator")
        void fivePassengerGroupUsesBranchAndBound() {
            SeatAllocationRequest req = buildRequest(5, "S1", false);
            SeatAllocationResult result = facade.allocate(req);

            assertEquals(AllocationStatus.CONFIRMED, result.status());
            assertEquals("COMPLEX_5_6", result.strategyUsed());
            assertEquals(5, result.assignments().size());
        }

        @Test
        @DisplayName("6-passenger group uses canonical worst-case LargeGroupBranchAndBoundAllocator")
        void sixPassengerGroupUsesBoundedWorstCasePath() {
            SeatAllocationRequest req = buildRequest(6, "S1", false);
            SeatAllocationResult result = facade.allocate(req);

            assertEquals(AllocationStatus.CONFIRMED, result.status());
            assertEquals("COMPLEX_5_6", result.strategyUsed());
            assertEquals(6, result.assignments().size());
        }
    }
}
