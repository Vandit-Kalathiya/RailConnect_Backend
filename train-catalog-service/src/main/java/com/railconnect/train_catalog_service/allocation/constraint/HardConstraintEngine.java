package com.railconnect.train_catalog_service.allocation.constraint;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Component
public class HardConstraintEngine {

    private static final Logger log = LoggerFactory.getLogger(HardConstraintEngine.class);

    private final List<HardConstraintRule> rules;

    public HardConstraintEngine(List<HardConstraintRule> rules) {
        this.rules = rules != null ? List.copyOf(rules) : Collections.emptyList();
    }

    public List<SeatCandidate> filter(
        List<SeatCandidate> candidates,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        if (candidates == null || candidates.isEmpty()) {
            return Collections.emptyList();
        }

        List<SeatCandidate> feasible = new ArrayList<>();

        for (SeatCandidate candidate : candidates) {
            boolean allSatisfied = true;
            for (HardConstraintRule rule : rules) {
                // Check against request-level context (using primary/first passenger if available)
                PassengerAllocationRequest primaryPax = !request.passengers().isEmpty() ? request.passengers().get(0) : null;
                if (!rule.isSatisfiedBy(candidate, primaryPax, request, snapshot)) {
                    allSatisfied = false;
                    log.debug("Seat {} rejected by rule {}: {}", candidate.seatId(), rule.violationCode(), rule.violationReason());
                    break;
                }
            }
            if (allSatisfied) {
                feasible.add(candidate);
            }
        }

        return feasible;
    }

    public boolean isCandidateFeasibleForPassenger(
        SeatCandidate candidate,
        PassengerAllocationRequest passenger,
        SeatAllocationRequest request,
        AvailabilitySnapshot snapshot
    ) {
        for (HardConstraintRule rule : rules) {
            if (!rule.isSatisfiedBy(candidate, passenger, request, snapshot)) {
                return false;
            }
        }
        return true;
    }
}
