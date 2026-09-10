package com.railconnect.train_catalog_service.allocation.group;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class LargeGroupBranchAndBoundAllocator implements GroupAllocationOptimizer {

    private static final Logger log = LoggerFactory.getLogger(LargeGroupBranchAndBoundAllocator.class);

    private final PreferenceScoringEngine scoringEngine;
    private final HardConstraintEngine hardConstraintEngine;
    private final TimedOptimizedGroupAllocator cpSatFallback;
    private final DeterministicGroupFallback deterministicFallback;
    private final AllocationProperties properties;

    public LargeGroupBranchAndBoundAllocator(
        PreferenceScoringEngine scoringEngine,
        HardConstraintEngine hardConstraintEngine,
        TimedOptimizedGroupAllocator cpSatFallback,
        DeterministicGroupFallback deterministicFallback,
        AllocationProperties properties
    ) {
        this.scoringEngine = scoringEngine;
        this.hardConstraintEngine = hardConstraintEngine;
        this.cpSatFallback = cpSatFallback;
        this.deterministicFallback = deterministicFallback;
        this.properties = properties;
    }

    @Override
    public AllocationStrategyType type() {
        return AllocationStrategyType.COMPLEX_5_6;
    }

    @Override
    public GroupAllocationResult allocate(
        SeatAllocationRequest request,
        List<ScoredCandidate> scored,
        AvailabilitySnapshot snapshot
    ) {
        int paxCount = request.passengers().size();
        GroupAllocationPolicy policy = request.groupPolicy() != null ? request.groupPolicy() : GroupAllocationPolicy.defaultPolicy();

        List<SeatCandidate> candidates = scored.stream().map(ScoredCandidate::candidate).toList();
        if (candidates.isEmpty()) {
            return GroupAllocationResult.infeasible("NO_FEASIBLE_CANDIDATES");
        }

        int allocCount = Math.min(paxCount, candidates.size());
        if (allocCount < paxCount) {
            // Insufficient confirmed seats -> fallback to deterministic partial assignment
            return deterministicFallback.allocate(request, scored, snapshot);
        }

        // Bounded pool for 5-6 pax (optimal for branch and bound performance)
        int poolSize = Math.min(candidates.size(), 16);
        List<SeatCandidate> pool = candidates.subList(0, poolSize);

        // Precompute score matrix and max single scores for upper-bound estimation
        double[][] scoreMatrix = new double[paxCount][poolSize];
        double[] maxSingleScores = new double[paxCount];
        for (int p = 0; p < paxCount; p++) {
            PassengerAllocationRequest pax = request.passengers().get(p);
            double maxS = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < poolSize; i++) {
                SeatCandidate c = pool.get(i);
                if (hardConstraintEngine.isCandidateFeasibleForPassenger(c, pax, request, snapshot)) {
                    double s = scoringEngine.score(c, pax, request, snapshot).totalScore();
                    scoreMatrix[p][i] = s;
                    if (s > maxS) maxS = s;
                } else {
                    scoreMatrix[p][i] = Double.NEGATIVE_INFINITY;
                }
            }
            maxSingleScores[p] = maxS != Double.NEGATIVE_INFINITY ? maxS : 0.0;
        }

        // Branch and Bound State
        SearchState state = new SearchState(
            System.currentTimeMillis(),
            properties != null ? properties.getBandThreeTimeBudgetMs() : 50
        );

        SeatCandidate[] currentPath = new SeatCandidate[paxCount];
        BitSet usedMask = new BitSet(poolSize);

        branchAndBound(0, paxCount, pool, scoreMatrix, currentPath, usedMask, 0.0, maxSingleScores, request, snapshot, policy, state);

        if (state.bestSolution != null) {
            return buildResult(request, state.bestSolution, state.bestScore, snapshot);
        }

        // If timed out or infeasible in B&B
        if (properties != null && properties.getFeatures() != null && properties.getFeatures().isCpSatEnabled()) {
            return cpSatFallback.allocate(request, scored, snapshot);
        }

        return deterministicFallback.allocate(request, scored, snapshot);
    }

    private void branchAndBound(
        int depth,
        int paxCount,
        List<SeatCandidate> pool,
        double[][] scoreMatrix,
        SeatCandidate[] currentPath,
        BitSet usedMask,
        double currentScore,
        double[] maxSingleScores,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot,
        GroupAllocationPolicy policy,
        SearchState state
    ) {
        if (System.currentTimeMillis() - state.startTime > state.timeBudgetMs) {
            state.timedOut = true;
            return;
        }

        if (depth == paxCount) {
            double totalScore = currentScore + evaluateCohesion(currentPath, paxCount);
            if (totalScore > state.bestScore) {
                state.bestScore = totalScore;
                state.bestSolution = currentPath.clone();
            }
            return;
        }

        // Optimistic upper bound pruning
        double remainingBound = 0.0;
        for (int p = depth; p < paxCount; p++) {
            remainingBound += maxSingleScores[p];
        }
        // Max possible cohesion among remaining + assigned
        remainingBound += (paxCount * (paxCount - 1) / 2.0) * 50.0;

        if (currentScore + remainingBound <= state.bestScore) {
            return; // Pruned
        }

        for (int i = 0; i < pool.size(); i++) {
            if (usedMask.get(i)) continue;

            double seatScore = scoreMatrix[depth][i];
            if (seatScore == Double.NEGATIVE_INFINITY) {
                continue;
            }

            SeatCandidate candidate = pool.get(i);

            // Pruning for hard keepTogether
            if (policy.hardConstraint() && policy.keepTogether() && depth > 0) {
                if (!candidate.coachNumber().equalsIgnoreCase(currentPath[0].coachNumber())) {
                    continue;
                }
                if (Math.abs(candidate.seatNumber() - currentPath[0].seatNumber()) > policy.maxSeparation()) {
                    continue;
                }
            }

            usedMask.set(i);
            currentPath[depth] = candidate;

            branchAndBound(
                depth + 1, paxCount, pool, scoreMatrix, currentPath, usedMask,
                currentScore + seatScore, maxSingleScores,
                request, snapshot, policy, state
            );

            usedMask.clear(i);
            currentPath[depth] = null;

            if (state.timedOut) return;
        }
    }

    private double evaluateCohesion(SeatCandidate[] path, int count) {
        if (count <= 1) return 0.0;
        double cohesion = 0.0;
        for (int i = 0; i < count; i++) {
            for (int j = i + 1; j < count; j++) {
                if (path[i].coachNumber().equalsIgnoreCase(path[j].coachNumber())) {
                    int dist = Math.abs(path[i].seatNumber() - path[j].seatNumber());
                    if (dist <= 4) cohesion += 50.0;
                    else if (dist <= 8) cohesion += 25.0;
                    else cohesion += 10.0;
                }
            }
        }
        return cohesion;
    }

    private GroupAllocationResult buildResult(
        SeatAllocationRequest request,
        SeatCandidate[] solution,
        double totalScore,
        AvailabilitySnapshot snapshot
    ) {
        List<PassengerAllocationAssignment> assignments = new ArrayList<>();
        int paxCount = request.passengers().size();

        for (int i = 0; i < paxCount; i++) {
            PassengerAllocationRequest pax = request.passengers().get(i);
            SeatCandidate seat = solution[i];
            ScoredCandidate sc = scoringEngine.score(seat, pax, request, snapshot);

            assignments.add(PassengerAllocationAssignment.confirmed(
                UUID.randomUUID().toString(),
                pax.passengerId(),
                seat,
                request.fromSegmentIndex(),
                request.toSegmentIndexExclusive(),
                sc.totalScore(),
                sc.breakdown()
            ));
        }

        AllocationQuality quality = totalScore / paxCount >= 160.0 ? AllocationQuality.EXCELLENT
            : (totalScore / paxCount >= 90.0 ? AllocationQuality.GOOD : AllocationQuality.ACCEPTABLE);

        return GroupAllocationResult.of(assignments, totalScore, quality);
    }

    private static class SearchState {
        final long startTime;
        final long timeBudgetMs;
        double bestScore = Double.NEGATIVE_INFINITY;
        SeatCandidate[] bestSolution = null;
        boolean timedOut = false;

        SearchState(long startTime, long timeBudgetMs) {
            this.startTime = startTime;
            this.timeBudgetMs = timeBudgetMs;
        }
    }
}
