package com.railconnect.train_catalog_service.allocation.reservation;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.train_catalog_service.allocation.availability.SeatSegmentOccupancy;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationResult;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationAssignment;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import com.railconnect.train_catalog_service.allocation.entity.SeatAllocationAssignmentEntity;
import com.railconnect.train_catalog_service.allocation.entity.SeatAllocationEntity;
import com.railconnect.train_catalog_service.allocation.entity.SeatSegmentOccupancyEntity;
import com.railconnect.train_catalog_service.allocation.exception.SeatClaimConflictException;
import com.railconnect.train_catalog_service.allocation.repository.SeatAllocationAssignmentRepository;
import com.railconnect.train_catalog_service.allocation.repository.SeatAllocationRepository;
import com.railconnect.train_catalog_service.allocation.repository.SeatSegmentOccupancyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);

    /** Bounded retries when a compare-and-set loses to a concurrent writer. */
    private static final int CLAIM_MAX_ATTEMPTS = 3;

    private final SeatSegmentOccupancyRepository occupancyRepository;
    private final SeatAllocationRepository allocationRepository;
    private final SeatAllocationAssignmentRepository assignmentRepository;
    private final AllocationProperties properties;

    public ReservationService(
        SeatSegmentOccupancyRepository occupancyRepository,
        SeatAllocationRepository allocationRepository,
        SeatAllocationAssignmentRepository assignmentRepository,
        AllocationProperties properties
    ) {
        this.occupancyRepository = occupancyRepository;
        this.allocationRepository = allocationRepository;
        this.assignmentRepository = assignmentRepository;
        this.properties = properties;
    }

    /**
     * Claims the berths proposed by the allocation engine.
     *
     * <p>Seats are <em>not</em> held. Each target seat is claimed with a compare-and-set on its
     * {@code version} column, so whoever commits first gets the berth and everyone else is told the
     * seat is gone. Nothing is reserved for a user who walks away: the seat stays sellable until a
     * payment actually completes.
     *
     * @return a successful reservation carrying the claimed seat ids, or a conflict/infeasible
     *         result that the caller turns into a "seats no longer available" response.
     */
    @Transactional
    public ReservationResult reserveAtomically(GroupAllocationResult proposal, SeatAllocationRequest request) {
        if (proposal == null || !proposal.feasible()) {
            return ReservationResult.infeasible(proposal != null ? proposal.failureReason() : "Infeasible proposal");
        }

        List<PassengerAllocationAssignment> confirmedAssignments = proposal.assignments().stream()
            .filter(a -> "CONFIRMED".equalsIgnoreCase(a.status()) && a.seatId() != null)
            .toList();

        if (confirmedAssignments.isEmpty()) {
            return ReservationResult.infeasible("Proposal contained no confirmable seat assignments");
        }

        List<String> targetSeatIds = confirmedAssignments.stream()
            .map(PassengerAllocationAssignment::seatId)
            .distinct()
            .sorted()
            .toList();

        // A plain read: no row is locked, so an abandoned checkout never blocks another buyer.
        List<SeatSegmentOccupancyEntity> rows = occupancyRepository.findAllById(targetSeatIds);
        if (rows.size() < targetSeatIds.size()) {
            return ReservationResult.conflict("One or more target seats could not be found");
        }

        Instant now = Instant.now();
        Map<String, SeatSegmentOccupancyEntity> rowsById = rows.stream()
            .collect(Collectors.toMap(SeatSegmentOccupancyEntity::getId, r -> r));

        for (PassengerAllocationAssignment assignment : confirmedAssignments) {
            SeatSegmentOccupancyEntity row = rowsById.get(assignment.seatId());
            if (row == null) {
                return ReservationResult.conflict("Seat row not found for ID: " + assignment.seatId());
            }

            BitSet occupied = SeatSegmentOccupancy.fromByteArray(row.getOccupiedSegmentsBitmap());
            BitSet requested = new BitSet();
            requested.set(assignment.fromSegmentIndex(), assignment.toSegmentIndexExclusive());

            BitSet intersection = (BitSet) occupied.clone();
            intersection.and(requested);

            if (!intersection.isEmpty()) {
                log.info("Seat {} ({}-{}) already taken for segments [{}, {})",
                    row.getId(), row.getCoachNumber(), row.getSeatNumber(),
                    assignment.fromSegmentIndex(), assignment.toSegmentIndexExclusive());
                return ReservationResult.conflict(
                    "Seat " + row.getCoachNumber() + "-" + row.getSeatNumber() + " has just been booked by someone else");
            }
        }

        // Compare-and-set each seat. The first UPDATE that does not land proves a concurrent
        // booking won the race, and the whole claim is abandoned so no partial booking survives.
        for (PassengerAllocationAssignment assignment : confirmedAssignments) {
            SeatSegmentOccupancyEntity row = rowsById.get(assignment.seatId());

            BitSet occupied = SeatSegmentOccupancy.fromByteArray(row.getOccupiedSegmentsBitmap());
            occupied.set(assignment.fromSegmentIndex(), assignment.toSegmentIndexExclusive());

            BitSet claimedMask = new BitSet();
            claimedMask.set(assignment.fromSegmentIndex(), assignment.toSegmentIndexExclusive());

            int updated = occupancyRepository.claimSegments(
                row.getId(),
                row.getVersion(),
                occupied.toByteArray(),
                claimedMask.toByteArray(),
                new BitSet().toByteArray(),
                now
            );

            if (updated == 0) {
                log.info("Lost race for seat {} ({}-{}) on train operation {}",
                    row.getId(), row.getCoachNumber(), row.getSeatNumber(), request.trainOperationId());
                // Rolls back every claim already made in this transaction.
                throw new SeatClaimConflictException(
                    "Seat " + row.getCoachNumber() + "-" + row.getSeatNumber() + " was booked by another passenger");
            }
        }

        // The allocation is recorded as CONFIRMED immediately: the seats are genuinely this
        // booking's now, and there is no hold to expire.
        return ReservationResult.success(null, null, targetSeatIds);
    }

    @Transactional
    public SeatAllocationEntity confirmReservation(String holdReference) {
        SeatAllocationEntity allocation = allocationRepository.findByHoldReference(holdReference)
            .orElseThrow(() -> new ResourceNotFoundException("SeatAllocation", "holdReference", holdReference));

        // Seats are claimed during allocation, so confirming is only a status transition.
        if ("CONFIRMED".equalsIgnoreCase(allocation.getStatus())) {
            return allocation;
        }

        allocation.setStatus("CONFIRMED");
        allocation.setUpdatedAt(Instant.now());
        return allocationRepository.save(allocation);
    }

    /**
     * Releases the seats belonging to an allocation.
     *
     * <p>Reached when a booking is cancelled or refunded. There is no hold-expiry equivalent any
     * more, because seats are never held in the first place.
     */
    @Transactional
    public void releaseHold(String holdReference) {
        Optional<SeatAllocationEntity> allocOpt = allocationRepository.findByHoldReference(holdReference);
        if (allocOpt.isEmpty()) {
            return;
        }

        SeatAllocationEntity allocation = allocOpt.get();
        if ("RELEASED".equalsIgnoreCase(allocation.getStatus()) || "CANCELLED".equalsIgnoreCase(allocation.getStatus())) {
            return;
        }

        releaseOccupanciesForAllocation(allocation);

        allocation.setStatus("RELEASED");
        allocation.setUpdatedAt(Instant.now());
        allocationRepository.save(allocation);
    }

    @Transactional
    public boolean cancelPassenger(String allocationId, String passengerId) {
        SeatAllocationEntity allocation = allocationRepository.findById(allocationId)
            .orElseThrow(() -> new ResourceNotFoundException("SeatAllocation", "id", allocationId));

        List<SeatAllocationAssignmentEntity> assignments = assignmentRepository.findByAllocationId(allocationId);
        SeatAllocationAssignmentEntity target = assignments.stream()
            .filter(a -> a.getPassengerId().equalsIgnoreCase(passengerId))
            .findFirst()
            .orElse(null);

        if (target == null || "CANCELLED".equalsIgnoreCase(target.getStatus())) {
            return false;
        }

        if ("CONFIRMED".equalsIgnoreCase(target.getStatus()) && target.getSeatId() != null) {
            releaseSeatSegments(target.getSeatId(), target.getFromSegmentIndex(), target.getToSegmentIndexExclusive());
        }

        target.setStatus("CANCELLED");
        assignmentRepository.save(target);
        return true;
    }

    @Transactional
    public boolean reallocateSeat(
        String allocationId,
        String passengerId,
        SeatCandidate newSeat,
        int fromSegment,
        int toSegment
    ) {
        SeatAllocationEntity allocation = allocationRepository.findById(allocationId)
            .orElseThrow(() -> new ResourceNotFoundException("SeatAllocation", "id", allocationId));

        List<SeatAllocationAssignmentEntity> assignments = assignmentRepository.findByAllocationId(allocationId);
        SeatAllocationAssignmentEntity target = assignments.stream()
            .filter(a -> a.getPassengerId().equalsIgnoreCase(passengerId))
            .findFirst()
            .orElse(null);

        if (target == null || newSeat == null) {
            return false;
        }

        Optional<SeatSegmentOccupancyEntity> newSeatRowOpt = occupancyRepository.findById(newSeat.seatId());
        if (newSeatRowOpt.isEmpty()) {
            return false;
        }

        SeatSegmentOccupancyEntity newSeatRow = newSeatRowOpt.get();
        BitSet newOccupied = SeatSegmentOccupancy.fromByteArray(newSeatRow.getOccupiedSegmentsBitmap());
        BitSet requested = new BitSet();
        requested.set(fromSegment, toSegment);

        BitSet intersection = (BitSet) newOccupied.clone();
        intersection.and(requested);
        if (!intersection.isEmpty()) {
            // New seat not available -> keep current seat
            return false;
        }

        // Claim the new seat first (compare-and-set). Only once that lands is the old one freed,
        // so a passenger is never left without a berth if the race is lost.
        BitSet claimedMask = new BitSet();
        claimedMask.set(fromSegment, toSegment);
        newOccupied.set(fromSegment, toSegment);

        int claimed = occupancyRepository.claimSegments(
            newSeatRow.getId(),
            newSeatRow.getVersion(),
            newOccupied.toByteArray(),
            claimedMask.toByteArray(),
            new BitSet().toByteArray(),
            Instant.now()
        );

        if (claimed == 0) {
            return false;
        }

        if (target.getSeatId() != null) {
            releaseSeatSegments(target.getSeatId(), target.getFromSegmentIndex(), target.getToSegmentIndexExclusive());
        }

        target.setSeatId(newSeat.seatId());
        target.setCoachNumber(newSeat.coachNumber());
        target.setSeatNumber(newSeat.seatNumber());
        target.setBerthType(newSeat.berthType());
        target.setStatus("CONFIRMED");
        assignmentRepository.save(target);

        allocation.setStatus("REALLOCATED");
        allocation.setUpdatedAt(Instant.now());
        allocationRepository.save(allocation);

        return true;
    }

    /**
     * Clears a seat's segments with a compare-and-set, retrying against a fresh read when another
     * transaction touched the row first.
     */
    private void releaseSeatSegments(String seatId, int fromSegment, int toSegmentExclusive) {
        for (int attempt = 0; attempt < CLAIM_MAX_ATTEMPTS; attempt++) {
            Optional<SeatSegmentOccupancyEntity> rowOpt = occupancyRepository.findById(seatId);
            if (rowOpt.isEmpty()) {
                return;
            }

            SeatSegmentOccupancyEntity row = rowOpt.get();
            BitSet occupied = SeatSegmentOccupancy.fromByteArray(row.getOccupiedSegmentsBitmap());
            occupied.clear(fromSegment, toSegmentExclusive);

            int updated = occupancyRepository.releaseSegments(
                row.getId(), row.getVersion(), occupied.toByteArray(), Instant.now());

            if (updated > 0) {
                return;
            }
        }
        log.warn("Could not release segments [{}, {}) on seat {} after {} attempts",
            fromSegment, toSegmentExclusive, seatId, CLAIM_MAX_ATTEMPTS);
    }

    private void releaseOccupanciesForAllocation(SeatAllocationEntity allocation) {
        List<SeatAllocationAssignmentEntity> assignments = assignmentRepository.findByAllocationId(allocation.getId());
        for (SeatAllocationAssignmentEntity a : assignments) {
            if ("CONFIRMED".equalsIgnoreCase(a.getStatus()) && a.getSeatId() != null) {
                releaseSeatSegments(a.getSeatId(), a.getFromSegmentIndex(), a.getToSegmentIndexExclusive());
            }
        }
    }
}
