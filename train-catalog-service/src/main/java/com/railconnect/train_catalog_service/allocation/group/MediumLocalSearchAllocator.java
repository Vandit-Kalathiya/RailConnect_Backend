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
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class MediumLocalSearchAllocator implements GroupAllocationOptimizer {

    private final PreferenceScoringEngine scoringEngine;
    private final HardConstraintEngine hardConstraintEngine;
    private final AllocationProperties properties;

    public MediumLocalSearchAllocator(
        PreferenceScoringEngine scoringEngine,
        HardConstraintEngine hardConstraintEngine,
        AllocationProperties properties
    ) {
        this.scoringEngine = scoringEngine;
        this.hardConstraintEngine = hardConstraintEngine;
        this.properties = properties;
    }

    @Override
    public AllocationStrategyType type() {
        return AllocationStrategyType.MEDIUM_3_4;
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

        // If fewer confirmed seats than requested, take what's available
        int allocatableCount = Math.min(paxCount, candidates.size());

        // Find initial assignment: best coach cluster or greedy
        List<SeatCandidate> initialSeats = findBestCoachCluster(request, candidates, allocatableCount, snapshot);

        // Map initial seats to passengers
        SeatCandidate[] currentAssignment = new SeatCandidate[allocatableCount];
        for (int i = 0; i < allocatableCount; i++) {
            currentAssignment[i] = initialSeats.get(i);
        }

        int maxRounds = properties != null ? properties.getMediumBandIterationCap() : 10;
        for (int round = 0; round < maxRounds; round++) {
            double bestGain = 0.0;
            int bestI = -1;
            int bestJ = -1;

            // Check all pairwise swaps among allocated passengers (at most 6 pairs for 4 pax)
            for (int i = 0; i < allocatableCount; i++) {
                for (int j = i + 1; j < allocatableCount; j++) {
                    PassengerAllocationRequest paxI = request.passengers().get(i);
                    PassengerAllocationRequest paxJ = request.passengers().get(j);
                    SeatCandidate seatI = currentAssignment[i];
                    SeatCandidate seatJ = currentAssignment[j];

                    // Check feasibility of swapped seats
                    if (hardConstraintEngine.isCandidateFeasibleForPassenger(seatJ, paxI, request, snapshot) &&
                        hardConstraintEngine.isCandidateFeasibleForPassenger(seatI, paxJ, request, snapshot)) {

                        double currentPairScore = scoringEngine.score(seatI, paxI, request, snapshot).totalScore()
                            + scoringEngine.score(seatJ, paxJ, request, snapshot).totalScore();
                        double swappedPairScore = scoringEngine.score(seatJ, paxI, request, snapshot).totalScore()
                            + scoringEngine.score(seatI, paxJ, request, snapshot).totalScore();

                        double gain = swappedPairScore - currentPairScore;
                        if (gain > bestGain) {
                            bestGain = gain;
                            bestI = i;
                            bestJ = j;
                        }
                    }
                }
            }

            if (bestGain > 0.001 && bestI != -1 && bestJ != -1) {
                // Apply improving swap
                SeatCandidate temp = currentAssignment[bestI];
                currentAssignment[bestI] = currentAssignment[bestJ];
                currentAssignment[bestJ] = temp;
            } else {
                break; // Converged
            }
        }

        // Hard keepTogether validation
        if (policy.hardConstraint() && policy.keepTogether() && allocatableCount > 1) {
            boolean exceedsSeparation = false;
            String firstCoach = currentAssignment[0].coachNumber();
            for (int i = 1; i < allocatableCount; i++) {
                if (!firstCoach.equalsIgnoreCase(currentAssignment[i].coachNumber())) {
                    exceedsSeparation = true;
                    break;
                }
                int dist = Math.abs(currentAssignment[i].seatNumber() - currentAssignment[0].seatNumber());
                if (dist > policy.maxSeparation()) {
                    exceedsSeparation = true;
                    break;
                }
            }
            if (exceedsSeparation) {
                return GroupAllocationResult.infeasible("GROUP_COHESION_INFEASIBLE");
            }
        }

        // Build assignments
        List<PassengerAllocationAssignment> assignments = new ArrayList<>();
        double totalScore = 0.0;

        for (int i = 0; i < allocatableCount; i++) {
            PassengerAllocationRequest pax = request.passengers().get(i);
            SeatCandidate seat = currentAssignment[i];
            ScoredCandidate sc = scoringEngine.score(seat, pax, request, snapshot);
            totalScore += sc.totalScore();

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

        // Add group cohesion bonus
        double cohesionScore = computeCohesionScore(currentAssignment, allocatableCount);
        totalScore += cohesionScore;

        AllocationQuality quality = classifyQuality(totalScore, allocatableCount, allocatableCount == paxCount);
        return GroupAllocationResult.of(assignments, totalScore, quality);
    }

    private List<SeatCandidate> findBestCoachCluster(
        SeatAllocationRequest request,
        List<SeatCandidate> candidates,
        int count,
        AvailabilitySnapshot snapshot
    ) {
        Map<String, List<SeatCandidate>> byCoach = new HashMap<>();
        for (SeatCandidate c : candidates) {
            byCoach.computeIfAbsent(c.coachNumber(), k -> new ArrayList<>()).add(c);
        }

        // Check if any coach has enough seats
        List<SeatCandidate> bestCluster = null;
        double bestClusterScore = Double.NEGATIVE_INFINITY;

        for (List<SeatCandidate> coachList : byCoach.values()) {
            if (coachList.size() >= count) {
                coachList.sort(Comparator.comparingInt(SeatCandidate::seatNumber));
                // Find tightest contiguous window
                for (int i = 0; i <= coachList.size() - count; i++) {
                    List<SeatCandidate> window = coachList.subList(i, i + count);
                    double windowScore = scoreWindow(window, request, snapshot);
                    if (windowScore > bestClusterScore) {
                        bestClusterScore = windowScore;
                        bestCluster = new ArrayList<>(window);
                    }
                }
            }
        }

        if (bestCluster != null) {
            return bestCluster;
        }

        // Fallback: take top candidates across coaches
        return candidates.subList(0, count);
    }

    private double scoreWindow(List<SeatCandidate> window, SeatAllocationRequest request, AvailabilitySnapshot snapshot) {
        double score = 0.0;
        for (int i = 0; i < window.size(); i++) {
            PassengerAllocationRequest pax = request.passengers().get(i);
            score += scoringEngine.score(window.get(i), pax, request, snapshot).totalScore();
        }
        int separation = window.get(window.size() - 1).seatNumber() - window.get(0).seatNumber();
        score -= (separation * 2.0);
        return score;
    }

    private double computeCohesionScore(SeatCandidate[] assignment, int count) {
        if (count <= 1) return 0.0;
        double cohesion = 0.0;
        for (int i = 0; i < count; i++) {
            for (int j = i + 1; j < count; j++) {
                if (assignment[i].coachNumber().equalsIgnoreCase(assignment[j].coachNumber())) {
                    int dist = Math.abs(assignment[i].seatNumber() - assignment[j].seatNumber());
                    if (dist <= 4) cohesion += 50.0;
                    else if (dist <= 8) cohesion += 25.0;
                    else cohesion += 10.0;
                }
            }
        }
        return cohesion;
    }

    private AllocationQuality classifyQuality(double score, int count, boolean fullConfirmed) {
        if (!fullConfirmed) return AllocationQuality.COMPROMISED;
        double avg = score / count;
        if (avg >= 160.0) return AllocationQuality.EXCELLENT;
        if (avg >= 90.0) return AllocationQuality.GOOD;
        if (avg >= 30.0) return AllocationQuality.ACCEPTABLE;
        return AllocationQuality.COMPROMISED;
    }
}
