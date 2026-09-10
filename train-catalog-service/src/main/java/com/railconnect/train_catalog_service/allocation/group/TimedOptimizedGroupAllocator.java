package com.railconnect.train_catalog_service.allocation.group;

import com.google.ortools.Loader;
import com.google.ortools.sat.BoolVar;
import com.google.ortools.sat.CpModel;
import com.google.ortools.sat.CpSolver;
import com.google.ortools.sat.CpSolverStatus;
import com.google.ortools.sat.LinearExpr;
import com.google.ortools.sat.LinearExprBuilder;
import com.google.ortools.sat.Literal;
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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class TimedOptimizedGroupAllocator implements GroupAllocationOptimizer {

    private static final Logger log = LoggerFactory.getLogger(TimedOptimizedGroupAllocator.class);
    private static final AtomicBoolean NATIVE_LOADED = new AtomicBoolean(false);

    private final PreferenceScoringEngine scoringEngine;
    private final HardConstraintEngine hardConstraintEngine;
    private final DeterministicGroupFallback fallback;
    private final AllocationProperties properties;

    public TimedOptimizedGroupAllocator(
        PreferenceScoringEngine scoringEngine,
        HardConstraintEngine hardConstraintEngine,
        DeterministicGroupFallback fallback,
        AllocationProperties properties
    ) {
        this.scoringEngine = scoringEngine;
        this.hardConstraintEngine = hardConstraintEngine;
        this.fallback = fallback;
        this.properties = properties;
        initializeNativeLibraries();
    }

    private void initializeNativeLibraries() {
        if (!NATIVE_LOADED.get()) {
            try {
                Loader.loadNativeLibraries();
                NATIVE_LOADED.set(true);
                log.info("Google OR-Tools CP-SAT native libraries loaded successfully");
            } catch (Throwable t) {
                log.warn("Could not load Google OR-Tools native libraries: {}. Will use deterministic solver fallback.", t.getMessage());
            }
        }
    }

    @Override
    public AllocationStrategyType type() {
        return AllocationStrategyType.CP_SAT_FALLBACK;
    }

    @Override
    public GroupAllocationResult allocate(
        SeatAllocationRequest request,
        List<ScoredCandidate> scored,
        AvailabilitySnapshot snapshot
    ) {
        if (!NATIVE_LOADED.get()) {
            return fallback.allocate(request, scored, snapshot);
        }

        int paxCount = request.passengers().size();
        List<SeatCandidate> candidates = scored.stream().map(ScoredCandidate::candidate).toList();
        if (candidates.isEmpty()) {
            return GroupAllocationResult.infeasible("NO_FEASIBLE_CANDIDATES");
        }

        if (candidates.size() < paxCount) {
            return fallback.allocate(request, scored, snapshot);
        }

        // Limit candidate pool size to top candidates (e.g. 24) to guarantee sub-50ms execution
        int poolSize = Math.min(candidates.size(), 24);
        List<SeatCandidate> pool = candidates.subList(0, poolSize);
        GroupAllocationPolicy policy = request.groupPolicy() != null ? request.groupPolicy() : GroupAllocationPolicy.defaultPolicy();

        long timeoutMs = properties != null ? properties.getOptimizerTimeoutMs() : 200;

        try {
            CpModel model = new CpModel();
            BoolVar[][] x = new BoolVar[paxCount][poolSize];

            // 1. Create binary decision variables x[p][s]
            for (int p = 0; p < paxCount; p++) {
                for (int s = 0; s < poolSize; s++) {
                    x[p][s] = model.newBoolVar("x_" + p + "_" + s);
                }
            }

            // 2. Each passenger must be assigned exactly 1 seat
            for (int p = 0; p < paxCount; p++) {
                LinearExprBuilder paxExpr = LinearExpr.newBuilder();
                for (int s = 0; s < poolSize; s++) {
                    paxExpr.add(x[p][s]);
                }
                model.addEquality(paxExpr, 1);
            }

            // 3. Each seat can be assigned to at most 1 passenger
            for (int s = 0; s < poolSize; s++) {
                LinearExprBuilder seatExpr = LinearExpr.newBuilder();
                for (int p = 0; p < paxCount; p++) {
                    seatExpr.add(x[p][s]);
                }
                model.addLessOrEqual(seatExpr, 1);
            }

            // 4. Hard constraints per passenger
            for (int p = 0; p < paxCount; p++) {
                PassengerAllocationRequest pax = request.passengers().get(p);
                for (int s = 0; s < poolSize; s++) {
                    SeatCandidate cand = pool.get(s);
                    if (!hardConstraintEngine.isCandidateFeasibleForPassenger(cand, pax, request, snapshot)) {
                        model.addEquality(x[p][s], 0);
                    }
                }
            }

            // 5. Hard keepTogether constraint (if enforced)
            if (policy.hardConstraint() && policy.keepTogether() && paxCount > 1) {
                for (int p1 = 0; p1 < paxCount; p1++) {
                    for (int p2 = p1 + 1; p2 < paxCount; p2++) {
                        for (int s1 = 0; s1 < poolSize; s1++) {
                            for (int s2 = 0; s2 < poolSize; s2++) {
                                if (s1 == s2) continue;
                                SeatCandidate c1 = pool.get(s1);
                                SeatCandidate c2 = pool.get(s2);
                                boolean sameCoach = c1.coachNumber().equalsIgnoreCase(c2.coachNumber());
                                int sep = sameCoach ? Math.abs(c1.seatNumber() - c2.seatNumber()) : 999;

                                if (!sameCoach || sep > policy.maxSeparation()) {
                                    // Cannot allocate both (x[p1][s1] + x[p2][s2] <= 1)
                                    LinearExprBuilder conflict = LinearExpr.newBuilder();
                                    conflict.add(x[p1][s1]);
                                    conflict.add(x[p2][s2]);
                                    model.addLessOrEqual(conflict, 1);
                                }
                            }
                        }
                    }
                }
            }

            // 6. Objective Function: Maximize sum(preference scores) + sum(group cohesion bonuses)
            LinearExprBuilder objective = LinearExpr.newBuilder();

            for (int p = 0; p < paxCount; p++) {
                PassengerAllocationRequest pax = request.passengers().get(p);
                for (int s = 0; s < poolSize; s++) {
                    SeatCandidate cand = pool.get(s);
                    double score = scoringEngine.score(cand, pax, request, snapshot).totalScore();
                    long scaledScore = (long) (score * 100);
                    objective.addTerm(x[p][s], scaledScore);
                }
            }

            // Group cohesion quadratic terms linearized with helper conjunctions
            for (int p1 = 0; p1 < paxCount; p1++) {
                for (int p2 = p1 + 1; p2 < paxCount; p2++) {
                    for (int s1 = 0; s1 < poolSize; s1++) {
                        for (int s2 = 0; s2 < poolSize; s2++) {
                            if (s1 == s2) continue;
                            SeatCandidate c1 = pool.get(s1);
                            SeatCandidate c2 = pool.get(s2);
                            if (c1.coachNumber().equalsIgnoreCase(c2.coachNumber())) {
                                int dist = Math.abs(c1.seatNumber() - c2.seatNumber());
                                long bonus = (dist <= 4 ? 15000L : (dist <= 8 ? 8000L : 2000L));

                                BoolVar pairAssigned = model.newBoolVar("pair_" + p1 + "_" + s1 + "_" + p2 + "_" + s2);
                                model.addBoolAnd(new Literal[]{x[p1][s1], x[p2][s2]}).onlyEnforceIf(pairAssigned);
                                model.addBoolOr(new Literal[]{x[p1][s1].not(), x[p2][s2].not()}).onlyEnforceIf(pairAssigned.not());
                                objective.addTerm(pairAssigned, bonus);
                            }
                        }
                    }
                }
            }

            model.maximize(objective);

            // 7. Solve with bounded time budget & limited search threads
            CpSolver solver = new CpSolver();
            solver.getParameters().setMaxTimeInSeconds(timeoutMs / 1000.0);
            solver.getParameters().setNumSearchWorkers(2);

            CpSolverStatus status = solver.solve(model);

            if (status == CpSolverStatus.OPTIMAL || status == CpSolverStatus.FEASIBLE) {
                List<PassengerAllocationAssignment> assignments = new ArrayList<>();
                double totalScore = 0.0;

                for (int p = 0; p < paxCount; p++) {
                    PassengerAllocationRequest pax = request.passengers().get(p);
                    for (int s = 0; s < poolSize; s++) {
                        if (solver.booleanValue(x[p][s])) {
                            SeatCandidate cand = pool.get(s);
                            ScoredCandidate sc = scoringEngine.score(cand, pax, request, snapshot);
                            totalScore += sc.totalScore();

                            assignments.add(PassengerAllocationAssignment.confirmed(
                                UUID.randomUUID().toString(),
                                pax.passengerId(),
                                cand,
                                request.fromSegmentIndex(),
                                request.toSegmentIndexExclusive(),
                                sc.totalScore(),
                                sc.breakdown()
                            ));
                            break;
                        }
                    }
                }

                if (assignments.size() == paxCount) {
                    AllocationQuality quality = totalScore / paxCount >= 160.0 ? AllocationQuality.EXCELLENT
                        : (totalScore / paxCount >= 90.0 ? AllocationQuality.GOOD : AllocationQuality.ACCEPTABLE);
                    return GroupAllocationResult.of(assignments, totalScore, quality);
                }
            } else if (status == CpSolverStatus.INFEASIBLE) {
                if (policy.hardConstraint() && policy.keepTogether()) {
                    return GroupAllocationResult.infeasible("GROUP_COHESION_INFEASIBLE");
                }
                return GroupAllocationResult.infeasible("NO_FEASIBLE_CANDIDATES");
            }

            log.info("CP-SAT solver returned status {}. Falling back to deterministic assignment.", status);
            return fallback.allocate(request, scored, snapshot);

        } catch (Throwable t) {
            log.error("CP-SAT solver exception: {}. Delegating to deterministic fallback.", t.getMessage());
            return fallback.allocate(request, scored, snapshot);
        }
    }
}
