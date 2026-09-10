package com.railconnect.train_catalog_service.allocation.group;

import com.railconnect.train_catalog_service.allocation.availability.AvailabilitySnapshot;
import com.railconnect.train_catalog_service.allocation.availability.StatusCapacity;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationResult;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationAssignment;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Component
public class BookingStatusResolver {

    public GroupAllocationResult resolveMixedStatusIfRequired(
        SeatAllocationRequest request,
        GroupAllocationResult confirmed,
        AvailabilitySnapshot snapshot
    ) {
        if (!confirmed.feasible() && confirmed.failureReason() != null &&
            confirmed.failureReason().equals("GROUP_COHESION_INFEASIBLE")) {
            return confirmed;
        }

        int requested = request.passengers().size();
        int confirmedCount = confirmed.assignments() != null ? confirmed.assignments().size() : 0;

        if (confirmedCount == requested) {
            return confirmed;
        }

        Set<String> assignedPaxIds = new HashSet<>();
        if (confirmed.assignments() != null) {
            for (PassengerAllocationAssignment a : confirmed.assignments()) {
                assignedPaxIds.add(a.passengerId());
            }
        }

        List<PassengerAllocationRequest> remaining = new ArrayList<>();
        for (PassengerAllocationRequest p : request.passengers()) {
            if (!assignedPaxIds.contains(p.passengerId())) {
                remaining.add(p);
            }
        }

        StatusCapacity capacity = snapshot.statusCapacity(request.requestedClass());

        if (confirmedCount == 0 && !capacity.hasRac() && !capacity.hasWaitlist()) {
            return GroupAllocationResult.regret("NO_INVENTORY_AVAILABLE");
        }

        List<PassengerAllocationAssignment> overflow = new ArrayList<>();
        int racPos = capacity.currentRacPosition();
        int wlPos = capacity.currentWaitlistPosition();
        int racAvail = capacity.racAvailable();
        int wlAvail = capacity.waitlistAvailable();

        for (PassengerAllocationRequest passenger : remaining) {
            if (racAvail > 0) {
                racPos++;
                racAvail--;
                overflow.add(PassengerAllocationAssignment.rac(
                    UUID.randomUUID().toString(),
                    passenger.passengerId(),
                    racPos,
                    request.fromSegmentIndex(),
                    request.toSegmentIndexExclusive()
                ));
            } else if (wlAvail > 0) {
                wlPos++;
                wlAvail--;
                overflow.add(PassengerAllocationAssignment.waitlist(
                    UUID.randomUUID().toString(),
                    passenger.passengerId(),
                    wlPos,
                    request.fromSegmentIndex(),
                    request.toSegmentIndexExclusive()
                ));
            } else {
                if (confirmedCount == 0) {
                    return GroupAllocationResult.regret("NO_INVENTORY_AVAILABLE");
                } else {
                    return GroupAllocationResult.regret("NO_INVENTORY_AVAILABLE");
                }
            }
        }

        return confirmed.withOverflowStatuses(overflow);
    }
}
