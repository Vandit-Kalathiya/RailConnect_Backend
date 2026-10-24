package com.railconnect.train_catalog_service.allocation.api;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshotProvider;
import com.railconnect.train_catalog_service.allocation.availability.CandidateSeatGenerator;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.constraint.HardConstraintEngine;
import com.railconnect.train_catalog_service.allocation.domain.AllocationExplanation;
import com.railconnect.train_catalog_service.allocation.domain.AllocationQuality;
import com.railconnect.train_catalog_service.allocation.domain.AllocationStatus;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationResult;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationAssignment;
import com.railconnect.train_catalog_service.allocation.domain.PassengerExplanation;
import com.railconnect.train_catalog_service.allocation.domain.ScoredCandidate;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationResult;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import com.railconnect.train_catalog_service.allocation.domain.SeatPreferenceProfile;
import com.railconnect.train_catalog_service.allocation.entity.SeatAllocationAssignmentEntity;
import com.railconnect.train_catalog_service.allocation.entity.SeatAllocationDecisionEntity;
import com.railconnect.train_catalog_service.allocation.entity.SeatAllocationEntity;
import com.railconnect.train_catalog_service.allocation.events.AllocationEventPublisher;
import com.railconnect.train_catalog_service.allocation.events.SeatAllocatedEvent;
import com.railconnect.train_catalog_service.allocation.events.SeatReleasedEvent;
import com.railconnect.train_catalog_service.allocation.events.SeatReservationConfirmedEvent;
import com.railconnect.train_catalog_service.allocation.exception.SeatClaimConflictException;
import com.railconnect.train_catalog_service.allocation.explanation.AllocationExplanationBuilder;
import com.railconnect.train_catalog_service.allocation.group.BookingStatusResolver;
import com.railconnect.train_catalog_service.allocation.metrics.AllocationMetricsService;
import com.railconnect.train_catalog_service.allocation.optimization.AllocationStrategy;
import com.railconnect.train_catalog_service.allocation.optimization.AllocationStrategySelector;
import com.railconnect.train_catalog_service.allocation.repository.SeatAllocationAssignmentRepository;
import com.railconnect.train_catalog_service.allocation.repository.SeatAllocationDecisionRepository;
import com.railconnect.train_catalog_service.allocation.repository.SeatAllocationRepository;
import com.railconnect.train_catalog_service.allocation.reservation.IdempotentAllocationGuard;
import com.railconnect.train_catalog_service.allocation.reservation.ReservationResult;
import com.railconnect.train_catalog_service.allocation.reservation.ReservationService;
import com.railconnect.train_catalog_service.allocation.scoring.PreferenceScoringEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class SeatAllocationFacade {

    private static final Logger log = LoggerFactory.getLogger(SeatAllocationFacade.class);

    private final AllocationRequestValidator validator;
    private final AvailabilitySnapshotProvider snapshotProvider;
    private final CandidateSeatGenerator candidateGenerator;
    private final HardConstraintEngine hardConstraintEngine;
    private final PreferenceScoringEngine scoringEngine;
    private final AllocationStrategySelector strategySelector;
    private final BookingStatusResolver bookingStatusResolver;
    private final ReservationService reservationService;
    private final AllocationExplanationBuilder explanationBuilder;
    private final AllocationMetricsService metricsService;
    private final IdempotentAllocationGuard idempotencyGuard;
    private final SeatAllocationRepository allocationRepository;
    private final SeatAllocationAssignmentRepository assignmentRepository;
    private final SeatAllocationDecisionRepository decisionRepository;
    private final AllocationEventPublisher eventPublisher;
    private final AllocationProperties properties;

    public SeatAllocationFacade(
        AllocationRequestValidator validator,
        AvailabilitySnapshotProvider snapshotProvider,
        CandidateSeatGenerator candidateGenerator,
        HardConstraintEngine hardConstraintEngine,
        PreferenceScoringEngine scoringEngine,
        AllocationStrategySelector strategySelector,
        BookingStatusResolver bookingStatusResolver,
        ReservationService reservationService,
        AllocationExplanationBuilder explanationBuilder,
        AllocationMetricsService metricsService,
        IdempotentAllocationGuard idempotencyGuard,
        SeatAllocationRepository allocationRepository,
        SeatAllocationAssignmentRepository assignmentRepository,
        SeatAllocationDecisionRepository decisionRepository,
        AllocationEventPublisher eventPublisher,
        AllocationProperties properties
    ) {
        this.validator = validator;
        this.snapshotProvider = snapshotProvider;
        this.candidateGenerator = candidateGenerator;
        this.hardConstraintEngine = hardConstraintEngine;
        this.scoringEngine = scoringEngine;
        this.strategySelector = strategySelector;
        this.bookingStatusResolver = bookingStatusResolver;
        this.reservationService = reservationService;
        this.explanationBuilder = explanationBuilder;
        this.metricsService = metricsService;
        this.idempotencyGuard = idempotencyGuard;
        this.allocationRepository = allocationRepository;
        this.assignmentRepository = assignmentRepository;
        this.decisionRepository = decisionRepository;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
    }

    public SeatAllocationResult allocate(SeatAllocationRequest request) {
        // Step 1: Defensive fail-fast validation before any DB/Redis lookup
        validator.validateOrThrow(request);

        // Step 2: Idempotency check
        if (request.bookingContext() != null && request.bookingContext().idempotencyKey() != null) {
            Optional<SeatAllocationResult> existing = idempotencyGuard.existingResultFor(request.bookingContext().idempotencyKey());
            if (existing.isPresent()) {
                log.info("Returning idempotent cached allocation for key {}", request.bookingContext().idempotencyKey());
                return existing.get();
            }
        }

        long startNanos = System.nanoTime();
        int maxAttempts = properties != null ? properties.getMaxRetryAttempts() : 3;

        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            // Step 3: Build point-in-time snapshot
            AvailabilitySnapshot snapshot = snapshotProvider.build(
                request.trainId(),
                request.trainOperationId(),
                request.journeyDate(),
                request.requestedClass()
            );

            // Step 4: Candidate funnel
            List<SeatCandidate> rawCandidates = candidateGenerator.generate(request, snapshot);
            List<SeatCandidate> feasible = hardConstraintEngine.filter(rawCandidates, request, snapshot);

            // Step 5: Scoring
            List<ScoredCandidate> scored = feasible.stream()
                .map(c -> scoringEngine.score(c, request, snapshot))
                .sorted(scoringEngine.deterministicTieBreaker())
                .toList();

            // Step 6: Strategy Routing (1-2 fast, 3-4 medium, 5-6 complex)
            AllocationStrategy strategy = strategySelector.select(request);
            GroupAllocationResult confirmedProposal = strategy.allocate(request, scored, snapshot);

            if (!confirmedProposal.feasible() && "GROUP_COHESION_INFEASIBLE".equals(confirmedProposal.failureReason())) {
                metricsService.recordFailure(request, "GROUP_COHESION_INFEASIBLE");
                return SeatAllocationResult.failed(request.requestId(), request.trainOperationId(), "GROUP_COHESION_INFEASIBLE", AllocationQuality.INFEASIBLE);
            }

            // Step 7: Mixed-Status Resolution (CONFIRMED / RAC / WAITLIST / REGRET)
            GroupAllocationResult proposal = bookingStatusResolver.resolveMixedStatusIfRequired(request, confirmedProposal, snapshot);

            if (!proposal.feasible()) {
                metricsService.recordFailure(request, proposal.failureReason() != null ? proposal.failureReason() : "NO_INVENTORY_AVAILABLE");
                return SeatAllocationResult.failed(request.requestId(), request.trainOperationId(), "NO_INVENTORY_AVAILABLE", AllocationQuality.FAILED);
            }

            // Step 8: Atomic seat claim via optimistic locking (compare-and-set on the row version).
            ReservationResult reservation;
            try {
                reservation = reservationService.reserveAtomically(proposal, request);
            } catch (SeatClaimConflictException raceLost) {
                // Another passenger committed first. Retrying would pick different seats and hand
                // this customer a berth the other one is paying for, so the race is surfaced as a
                // definite "seats are gone" outcome instead.
                log.info("Seat claim lost to a concurrent booking: {}", raceLost.getMessage());
                metricsService.recordFailure(request, "SEAT_CLAIM_CONFLICT");
                return SeatAllocationResult.failed(
                    request.requestId(), request.trainOperationId(),
                    "SEAT_CLAIM_CONFLICT", AllocationQuality.FAILED);
            }

            if (reservation.isSuccess()) {
                SeatAllocationResult result = finalizeAllocation(request, proposal, reservation, strategy, snapshot.version());
                metricsService.recordSuccess(request, result, strategy, System.nanoTime() - startNanos);
                return result;
            }

            log.warn("Allocation attempt {} failed due to {}. Retrying against updated snapshot...", attempt + 1, reservation.status());
            metricsService.recordConflictRetry(request, attempt);
        }

        metricsService.recordFailure(request, "RETRIES_EXHAUSTED");
        return SeatAllocationResult.failed(request.requestId(), request.trainOperationId(), "RETRIES_EXHAUSTED", AllocationQuality.FAILED);
    }

    public SeatAllocationResult preview(SeatAllocationRequest request) {
        validator.validateOrThrow(request);

        AvailabilitySnapshot snapshot = snapshotProvider.build(
            request.trainId(),
            request.trainOperationId(),
            request.journeyDate(),
            request.requestedClass()
        );

        List<SeatCandidate> rawCandidates = candidateGenerator.generate(request, snapshot);
        List<SeatCandidate> feasible = hardConstraintEngine.filter(rawCandidates, request, snapshot);

        List<ScoredCandidate> scored = feasible.stream()
            .map(c -> scoringEngine.score(c, request, snapshot))
            .sorted(scoringEngine.deterministicTieBreaker())
            .toList();

        AllocationStrategy strategy = strategySelector.select(request);
        GroupAllocationResult confirmedProposal = strategy.allocate(request, scored, snapshot);

        if (!confirmedProposal.feasible() && "GROUP_COHESION_INFEASIBLE".equals(confirmedProposal.failureReason())) {
            return SeatAllocationResult.failed(request.requestId(), request.trainOperationId(), "GROUP_COHESION_INFEASIBLE", AllocationQuality.INFEASIBLE);
        }

        GroupAllocationResult proposal = bookingStatusResolver.resolveMixedStatusIfRequired(request, confirmedProposal, snapshot);
        if (!proposal.feasible()) {
            return SeatAllocationResult.failed(request.requestId(), request.trainOperationId(), "NO_INVENTORY_AVAILABLE", AllocationQuality.FAILED);
        }

        AllocationExplanation explanation = explanationBuilder.build(proposal);
        return SeatAllocationResult.success(
            "PREVIEW-" + UUID.randomUUID().toString().substring(0, 8),
            request.requestId(),
            request.trainOperationId(),
            AllocationStatus.PREVIEW,
            explanation.overallQuality(),
            null,
            null,
            proposal.assignments(),
            explanation,
            strategy.name()
        );
    }

    @Transactional
    public SeatAllocationResult confirm(String holdReference) {
        SeatAllocationEntity entity = reservationService.confirmReservation(holdReference);
        List<PassengerAllocationAssignment> assignments = loadAssignments(entity.getId());
        AllocationExplanation explanation = buildStoredExplanation(entity, assignments);

        eventPublisher.publishReservationConfirmed(new SeatReservationConfirmedEvent(
            entity.getId(),
            entity.getHoldReference(),
            entity.getTrainOperationId(),
            assignments.stream().map(a -> a.coachNumber() + "-" + a.seatNumber()).toList(),
            Instant.now()
        ));

        return SeatAllocationResult.success(
            entity.getId(),
            entity.getRequestId(),
            entity.getTrainOperationId(),
            AllocationStatus.CONFIRMED,
            AllocationQuality.valueOf(entity.getQuality()),
            entity.getHoldReference(),
            entity.getExpiresAt(),
            assignments,
            explanation,
            entity.getStrategyUsed()
        );
    }

    @Transactional
    public void release(String holdReference, String reason) {
        reservationService.releaseHold(holdReference);
        Optional<SeatAllocationEntity> opt = allocationRepository.findByHoldReference(holdReference);
        opt.ifPresent(entity -> eventPublisher.publishSeatReleased(new SeatReleasedEvent(
            entity.getId(),
            entity.getHoldReference(),
            entity.getTrainOperationId(),
            reason != null ? reason : "USER_RELEASED",
            Collections.emptyList(),
            Instant.now()
        )));
    }

    @Transactional
    public boolean cancelPassenger(String allocationId, String passengerId) {
        return reservationService.cancelPassenger(allocationId, passengerId);
    }

    @Transactional
    public boolean reallocate(String allocationId, String passengerId, SeatPreferenceProfile newPrefs) {
        Optional<SeatAllocationEntity> allocOpt = allocationRepository.findById(allocationId);
        if (allocOpt.isEmpty()) return false;

        SeatAllocationEntity allocation = allocOpt.get();
        AvailabilitySnapshot snapshot = snapshotProvider.build(
            allocation.getTrainOperationId(),
            allocation.getTrainOperationId(),
            allocation.getTravelDate(),
            allocation.getTravelClass()
        );

        List<SeatCandidate> raw = snapshot.allSeats().stream()
            .filter(s -> allocation.getTravelClass().equalsIgnoreCase(s.travelClass()))
            .filter(s -> s.occupiedSegments().isEmpty())
            .map(s -> new SeatCandidate(s.seatId(), s.coachNumber(), s.coachNumber(), s.seatNumber(), s.travelClass(), s.berthType(), s.position(), s.isAccessible(), s.isNearLavatory(), s.deck(), 100.0))
            .toList();

        if (raw.isEmpty()) return false;

        SeatCandidate bestCandidate = raw.get(0);
        return reservationService.reallocateSeat(allocationId, passengerId, bestCandidate, 0, 10);
    }

    private SeatAllocationResult finalizeAllocation(
        SeatAllocationRequest request,
        GroupAllocationResult proposal,
        ReservationResult reservation,
        AllocationStrategy strategy,
        long snapshotVersion
    ) {
        AllocationExplanation explanation = explanationBuilder.build(proposal);
        String allocationId = UUID.randomUUID().toString();
        Instant now = Instant.now();

        SeatAllocationEntity entity = new SeatAllocationEntity(
            allocationId,
            request.requestId() != null ? request.requestId() : UUID.randomUUID().toString(),
            request.trainOperationId(),
            request.journeyDate(),
            request.requestedClass(),
            // The berths are genuinely claimed at this point, so the allocation is CONFIRMED on
            // creation. There is no hold to expire: an abandoned checkout simply leaves the seats
            // sellable to the next passenger.
            "CONFIRMED",
            explanation.overallQuality().name(),
            request.bookingContext() != null ? request.bookingContext().idempotencyKey() : null,
            snapshotVersion,
            strategy.name(),
            // No hold reference is minted any more; the allocation id is the only handle callers need.
            null,
            null,
            now,
            now
        );

        List<SeatAllocationAssignmentEntity> assignmentEntities = new ArrayList<>();
        List<SeatAllocationDecisionEntity> decisionEntities = new ArrayList<>();

        for (PassengerAllocationAssignment a : proposal.assignments()) {
            SeatAllocationAssignmentEntity aEntity = new SeatAllocationAssignmentEntity(
                UUID.randomUUID().toString(),
                entity,
                a.passengerId(),
                a.seatId(),
                a.coachNumber(),
                a.seatNumber(),
                a.berthType(),
                a.fromSegmentIndex(),
                a.toSegmentIndexExclusive(),
                a.status(),
                a.queuePosition()
            );
            assignmentEntities.add(aEntity);

            SeatAllocationDecisionEntity dEntity = new SeatAllocationDecisionEntity(
                UUID.randomUUID().toString(),
                entity,
                a.passengerId(),
                a.seatId(),
                a.score(),
                a.scoreBreakdown() != null ? a.scoreBreakdown().toString() : "{}",
                explanation.overallReasons().toString(),
                explanation.overallTradeOffs().toString(),
                strategy.name()
            );
            decisionEntities.add(dEntity);
        }

        entity.setAssignments(assignmentEntities);
        entity.setDecisions(decisionEntities);

        allocationRepository.save(entity);

        try {
            eventPublisher.publishSeatAllocated(new SeatAllocatedEvent(
                allocationId,
                entity.getRequestId(),
                entity.getTrainOperationId(),
                reservation.holdReference(),
                reservation.expiresAt(),
                proposal.assignments(),
                explanation.overallQuality().name(),
                strategy.name(),
                now
            ));
        } catch (Exception ex) {
            log.warn("Failed to publish seat allocated event: {}", ex.getMessage());
        }

        return SeatAllocationResult.success(
            allocationId,
            entity.getRequestId(),
            entity.getTrainOperationId(),
            AllocationStatus.CONFIRMED,
            explanation.overallQuality(),
            null,
            null,
            proposal.assignments(),
            explanation,
            strategy.name()
        );
    }

    private List<PassengerAllocationAssignment> loadAssignments(String allocationId) {
        List<SeatAllocationAssignmentEntity> list = assignmentRepository.findByAllocationId(allocationId);
        List<PassengerAllocationAssignment> result = new ArrayList<>();
        for (SeatAllocationAssignmentEntity a : list) {
            result.add(new PassengerAllocationAssignment(
                a.getId(),
                a.getPassengerId(),
                a.getSeatId(),
                a.getCoachNumber(),
                a.getSeatNumber(),
                a.getBerthType(),
                a.getBerthType(),
                a.getFromSegmentIndex(),
                a.getToSegmentIndexExclusive(),
                a.getStatus(),
                a.getQueuePosition(),
                100.0,
                Collections.emptyMap()
            ));
        }
        return result;
    }

    private AllocationExplanation buildStoredExplanation(SeatAllocationEntity entity, List<PassengerAllocationAssignment> assignments) {
        List<PassengerExplanation> perPax = new ArrayList<>();
        for (PassengerAllocationAssignment a : assignments) {
            perPax.add(new PassengerExplanation(
                a.passengerId(),
                a.coachNumber() != null ? (a.coachNumber() + "-" + a.seatNumber()) : a.status(),
                100.0,
                AllocationQuality.valueOf(entity.getQuality()),
                List.of("Confirmed allocation"),
                Collections.emptyList(),
                a.status()
            ));
        }
        return new AllocationExplanation(
            perPax,
            AllocationQuality.valueOf(entity.getQuality()),
            100.0,
            List.of("Confirmed allocation"),
            Collections.emptyList()
        );
    }
}
