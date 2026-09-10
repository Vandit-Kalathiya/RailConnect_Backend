package com.railconnect.train_catalog_service.allocation.group;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.constraint.HardConstraintEngine;
import com.railconnect.train_catalog_service.allocation.domain.AllocationQuality;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationPolicy;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationResult;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationAssignment;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.ScoredCandidate;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import com.railconnect.train_catalog_service.allocation.optimization.AllocationStrategyType;
import com.railconnect.train_catalog_service.allocation.scoring.PreferenceScoringEngine;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
public class FastPathAllocator implements GroupAllocationOptimizer {

    private final PreferenceScoringEngine scoringEngine;
    private final HardConstraintEngine hardConstraintEngine;

    public FastPathAllocator(
        PreferenceScoringEngine scoringEngine,
        HardConstraintEngine hardConstraintEngine
    ) {
        this.scoringEngine = scoringEngine;
        this.hardConstraintEngine = hardConstraintEngine;
    }

    @Override
    public AllocationStrategyType type() {
        return AllocationStrategyType.FAST_1_2;
    }

    @Override
    public GroupAllocationResult allocate(
        SeatAllocationRequest request,
        List<ScoredCandidate> scored,
        AvailabilitySnapshot snapshot
    ) {
        int paxCount = request.passengers().size();
        if (paxCount == 1) {
            return allocateSingle(request, scored, snapshot);
        } else if (paxCount == 2) {
            return allocatePair(request, scored, snapshot);
        }
        throw new IllegalArgumentException("FastPathAllocator only supports 1 or 2 passengers, received: " + paxCount);
    }

    private GroupAllocationResult allocateSingle(
        SeatAllocationRequest request,
        List<ScoredCandidate> scored,
        AvailabilitySnapshot snapshot
    ) {
        PassengerAllocationRequest pax = request.passengers().get(0);

        List<ScoredCandidate> filtered = new ArrayList<>();
        for (ScoredCandidate sc : scored) {
            if (hardConstraintEngine.isCandidateFeasibleForPassenger(sc.candidate(), pax, request, snapshot)) {
                // Re-score specifically for this passenger
                ScoredCandidate specific = scoringEngine.score(sc.candidate(), pax, request, snapshot);
                filtered.add(specific);
            }
        }

        if (filtered.isEmpty()) {
            return GroupAllocationResult.infeasible("No feasible seat found matching passenger hard constraints");
        }

        filtered.sort(scoringEngine.deterministicTieBreaker());
        ScoredCandidate best = filtered.get(0);

        AllocationQuality quality = classifyQuality(best.totalScore(), 1);
        PassengerAllocationAssignment assignment = PassengerAllocationAssignment.confirmed(
            UUID.randomUUID().toString(),
            pax.passengerId(),
            best.candidate(),
            request.fromSegmentIndex(),
            request.toSegmentIndexExclusive(),
            best.totalScore(),
            best.breakdown()
        );

        return GroupAllocationResult.of(List.of(assignment), best.totalScore(), quality);
    }

    private GroupAllocationResult allocatePair(
        SeatAllocationRequest request,
        List<ScoredCandidate> scored,
        AvailabilitySnapshot snapshot
    ) {
        PassengerAllocationRequest pax0 = request.passengers().get(0);
        PassengerAllocationRequest pax1 = request.passengers().get(1);
        GroupAllocationPolicy policy = request.groupPolicy() != null ? request.groupPolicy() : GroupAllocationPolicy.defaultPolicy();

        List<SeatCandidate> candidates = scored.stream().map(ScoredCandidate::candidate).toList();
        if (candidates.size() < 2) {
            // Insufficient confirmed seats for both passengers — return best available confirmed
            if (candidates.size() == 1) {
                SeatCandidate c0 = candidates.get(0);
                ScoredCandidate sc0 = scoringEngine.score(c0, pax0, request, snapshot);
                PassengerAllocationAssignment a0 = PassengerAllocationAssignment.confirmed(
                    UUID.randomUUID().toString(), pax0.passengerId(), c0,
                    request.fromSegmentIndex(), request.toSegmentIndexExclusive(), sc0.totalScore(), sc0.breakdown()
                );
                return GroupAllocationResult.of(List.of(a0), sc0.totalScore(), AllocationQuality.COMPROMISED);
            }
            return GroupAllocationResult.infeasible("NO_FEASIBLE_CANDIDATES");
        }

        // Evaluate all candidate pairs (i, j) among top candidates
        int searchLimit = Math.min(candidates.size(), 15);
        double bestScore = Double.NEGATIVE_INFINITY;
        SeatCandidate bestC0 = null;
        SeatCandidate bestC1 = null;
        ScoredCandidate bestSc0 = null;
        ScoredCandidate bestSc1 = null;
        boolean foundFeasibleCohesion = false;

        for (int i = 0; i < searchLimit; i++) {
            SeatCandidate cA = candidates.get(i);
            for (int j = 0; j < searchLimit; j++) {
                if (i == j) continue;
                SeatCandidate cB = candidates.get(j);

                // Option 1: Pax0 -> cA, Pax1 -> cB
                if (hardConstraintEngine.isCandidateFeasibleForPassenger(cA, pax0, request, snapshot) &&
                    hardConstraintEngine.isCandidateFeasibleForPassenger(cB, pax1, request, snapshot)) {

                    boolean sameCoach = cA.coachNumber().equalsIgnoreCase(cB.coachNumber());
                    int separation = sameCoach ? Math.abs(cA.seatNumber() - cB.seatNumber()) : 999;

                    if (policy.hardConstraint() && policy.keepTogether() && separation > policy.maxSeparation()) {
                        continue; // Violates hard cohesion constraint
                    }
                    foundFeasibleCohesion = true;

                    ScoredCandidate s0 = scoringEngine.score(cA, pax0, request, snapshot);
                    ScoredCandidate s1 = scoringEngine.score(cB, pax1, request, snapshot);
                    double pairScore = s0.totalScore() + s1.totalScore();
                    if (sameCoach) {
                        pairScore += (separation <= 4 ? 150.0 : 50.0);
                    }

                    if (pairScore > bestScore || (pairScore == bestScore && isTieBreakPreferred(cA, cB, bestC0, bestC1))) {
                        bestScore = pairScore;
                        bestC0 = cA;
                        bestC1 = cB;
                        bestSc0 = s0;
                        bestSc1 = s1;
                    }
                }
            }
        }

        if (policy.hardConstraint() && policy.keepTogether() && !foundFeasibleCohesion) {
            return GroupAllocationResult.infeasible("GROUP_COHESION_INFEASIBLE");
        }

        if (bestC0 == null || bestC1 == null) {
            return GroupAllocationResult.infeasible("NO_FEASIBLE_CANDIDATES");
        }

        AllocationQuality quality = classifyQuality(bestScore, 2);
        PassengerAllocationAssignment a0 = PassengerAllocationAssignment.confirmed(
            UUID.randomUUID().toString(), pax0.passengerId(), bestC0,
            request.fromSegmentIndex(), request.toSegmentIndexExclusive(), bestSc0.totalScore(), bestSc0.breakdown()
        );
        PassengerAllocationAssignment a1 = PassengerAllocationAssignment.confirmed(
            UUID.randomUUID().toString(), pax1.passengerId(), bestC1,
            request.fromSegmentIndex(), request.toSegmentIndexExclusive(), bestSc1.totalScore(), bestSc1.breakdown()
        );

        return GroupAllocationResult.of(List.of(a0, a1), bestScore, quality);
    }

    private boolean isTieBreakPreferred(SeatCandidate cA, SeatCandidate cB, SeatCandidate prevA, SeatCandidate prevB) {
        if (prevA == null) return true;
        int cmpA = cA.seatId().compareTo(prevA.seatId());
        if (cmpA != 0) return cmpA < 0;
        return cB.seatId().compareTo(prevB.seatId()) < 0;
    }

    private AllocationQuality classifyQuality(double score, int paxCount) {
        double avg = score / paxCount;
        if (avg >= 150.0) return AllocationQuality.EXCELLENT;
        if (avg >= 80.0) return AllocationQuality.GOOD;
        if (avg >= 30.0) return AllocationQuality.ACCEPTABLE;
        return AllocationQuality.COMPROMISED;
    }
}
