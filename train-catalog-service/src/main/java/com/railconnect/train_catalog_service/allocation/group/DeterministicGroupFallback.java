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
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class DeterministicGroupFallback implements GroupAllocationOptimizer {

    private final PreferenceScoringEngine scoringEngine;
    private final HardConstraintEngine hardConstraintEngine;

    public DeterministicGroupFallback(
        PreferenceScoringEngine scoringEngine,
        HardConstraintEngine hardConstraintEngine
    ) {
        this.scoringEngine = scoringEngine;
        this.hardConstraintEngine = hardConstraintEngine;
    }

    @Override
    public AllocationStrategyType type() {
        return AllocationStrategyType.DETERMINISTIC_FALLBACK;
    }

    @Override
    public GroupAllocationResult allocate(
        SeatAllocationRequest request,
        List<ScoredCandidate> scored,
        AvailabilitySnapshot snapshot
    ) {
        int paxCount = request.passengers().size();
        GroupAllocationPolicy policy = request.groupPolicy() != null ? request.groupPolicy() : GroupAllocationPolicy.defaultPolicy();

        List<SeatCandidate> available = new ArrayList<>(scored.stream().map(ScoredCandidate::candidate).toList());
        if (available.isEmpty()) {
            return GroupAllocationResult.infeasible("NO_FEASIBLE_CANDIDATES");
        }

        // Group seats by coach
        Map<String, List<SeatCandidate>> byCoach = new HashMap<>();
        for (SeatCandidate c : available) {
            byCoach.computeIfAbsent(c.coachNumber(), k -> new ArrayList<>()).add(c);
        }

        // Pick coach with largest available seats
        List<SeatCandidate> chosenCoachSeats = byCoach.values().stream()
            .max(Comparator.comparingInt(List::size))
            .orElse(available);

        chosenCoachSeats.sort(Comparator.comparingInt(SeatCandidate::seatNumber));

        List<PassengerAllocationAssignment> assignments = new ArrayList<>();
        Set<String> usedSeats = new HashSet<>();
        double totalScore = 0.0;

        int allocCount = Math.min(paxCount, available.size());

        for (int pIdx = 0; pIdx < allocCount; pIdx++) {
            PassengerAllocationRequest pax = request.passengers().get(pIdx);

            // Find best available seat in chosen coach, or fallback to any available
            SeatCandidate bestSeat = null;
            ScoredCandidate bestSc = null;

            for (SeatCandidate c : chosenCoachSeats) {
                if (!usedSeats.contains(c.seatId()) && hardConstraintEngine.isCandidateFeasibleForPassenger(c, pax, request, snapshot)) {
                    ScoredCandidate sc = scoringEngine.score(c, pax, request, snapshot);
                    if (bestSc == null || sc.totalScore() > bestSc.totalScore()) {
                        bestSeat = c;
                        bestSc = sc;
                    }
                }
            }

            if (bestSeat == null) {
                for (SeatCandidate c : available) {
                    if (!usedSeats.contains(c.seatId()) && hardConstraintEngine.isCandidateFeasibleForPassenger(c, pax, request, snapshot)) {
                        ScoredCandidate sc = scoringEngine.score(c, pax, request, snapshot);
                        if (bestSc == null || sc.totalScore() > bestSc.totalScore()) {
                            bestSeat = c;
                            bestSc = sc;
                        }
                    }
                }
            }

            if (bestSeat != null) {
                usedSeats.add(bestSeat.seatId());
                totalScore += bestSc.totalScore();
                assignments.add(PassengerAllocationAssignment.confirmed(
                    UUID.randomUUID().toString(),
                    pax.passengerId(),
                    bestSeat,
                    request.fromSegmentIndex(),
                    request.toSegmentIndexExclusive(),
                    bestSc.totalScore(),
                    bestSc.breakdown()
                ));
            }
        }

        if (policy.hardConstraint() && policy.keepTogether() && assignments.size() > 1) {
            String c0 = assignments.get(0).coachNumber();
            for (int i = 1; i < assignments.size(); i++) {
                if (!c0.equalsIgnoreCase(assignments.get(i).coachNumber()) ||
                    Math.abs(assignments.get(i).seatNumber() - assignments.get(0).seatNumber()) > policy.maxSeparation()) {
                    return GroupAllocationResult.infeasible("GROUP_COHESION_INFEASIBLE");
                }
            }
        }

        AllocationQuality quality = assignments.size() == paxCount ? AllocationQuality.GOOD : AllocationQuality.COMPROMISED;
        return GroupAllocationResult.of(assignments, totalScore, quality);
    }
}
