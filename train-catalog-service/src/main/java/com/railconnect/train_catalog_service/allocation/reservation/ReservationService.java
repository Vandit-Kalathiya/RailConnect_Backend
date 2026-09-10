package com.railconnect.train_catalog_service.allocation.reservation;

import com.railconnect.common.exception.HoldExpiredException;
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
import com.railconnect.train_catalog_service.allocation.repository.SeatAllocationAssignmentRepository;
import com.railconnect.train_catalog_service.allocation.repository.SeatAllocationRepository;
import com.railconnect.train_catalog_service.allocation.repository.SeatSegmentOccupancyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);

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

    @Transactional
    public ReservationResult reserveAtomically(GroupAllocationResult proposal, SeatAllocationRequest request) {
        if (proposal == null || !proposal.feasible()) {
            return ReservationResult.infeasible(proposal != null ? proposal.failureReason() : "Infeasible proposal");
        }

        List<PassengerAllocationAssignment> confirmedAssignments = proposal.assignments().stream()
            .filter(a -> "CONFIRMED".equalsIgnoreCase(a.status()) && a.seatId() != null)
            .toList();

        List<String> targetSeatIds = confirmedAssignments.stream().map(PassengerAllocationAssignment::seatId).toList();
        List<SeatSegmentOccupancyEntity> lockedRows = occupancyRepository.findAllByIdForUpdate(targetSeatIds);

        if (lockedRows.size() < targetSeatIds.size()) {
            return ReservationResult.conflict("One or more target seats could not be found or locked");
        }

        // Verify segment availability on current database rows
        for (PassengerAllocationAssignment assignment : confirmedAssignments) {
            SeatSegmentOccupancyEntity row = lockedRows.stream()
                .filter(r -> r.getId().equals(assignment.seatId()))
                .findFirst()
                .orElse(null);

            if (row == null) {
                return ReservationResult.conflict("Seat row not found for ID: " + assignment.seatId());
            }

            BitSet occupied = SeatSegmentOccupancy.fromByteArray(row.getOccupiedSegmentsBitmap());
            BitSet requested = new BitSet();
            requested.set(assignment.fromSegmentIndex(), assignment.toSegmentIndexExclusive());

            BitSet intersection = (BitSet) occupied.clone();
            intersection.and(requested);

            if (!intersection.isEmpty()) {
                log.warn("Reservation conflict detected on seat {} for segments [{}, {})",
                    row.getId(), assignment.fromSegmentIndex(), assignment.toSegmentIndexExclusive());
                return ReservationResult.conflict("Seat " + row.getCoachNumber() + "-" + row.getSeatNumber() + " was occupied by a concurrent reservation");
            }
        }

        // Apply reservations
        Instant now = Instant.now();
        for (PassengerAllocationAssignment assignment : confirmedAssignments) {
            SeatSegmentOccupancyEntity row = lockedRows.stream()
                .filter(r -> r.getId().equals(assignment.seatId()))
                .findFirst()
                .orElseThrow();

            BitSet occupied = SeatSegmentOccupancy.fromByteArray(row.getOccupiedSegmentsBitmap());
            occupied.set(assignment.fromSegmentIndex(), assignment.toSegmentIndexExclusive());

            row.setOccupiedSegmentsBitmap(occupied.toByteArray());
            row.setUpdatedAt(now);
            occupancyRepository.save(row);
        }

        long ttlSeconds = properties != null ? properties.getHoldTtlSeconds() : 300;
        String holdRef = "HOLD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Instant expiresAt = now.plus(Duration.ofSeconds(ttlSeconds));

        return ReservationResult.success(holdRef, expiresAt, targetSeatIds);
    }

    @Transactional
    public SeatAllocationEntity confirmReservation(String holdReference) {
        SeatAllocationEntity allocation = allocationRepository.findByHoldReference(holdReference)
            .orElseThrow(() -> new ResourceNotFoundException("SeatAllocation", "holdReference", holdReference));

        if ("CONFIRMED".equalsIgnoreCase(allocation.getStatus())) {
            return allocation;
        }

        if (allocation.getExpiresAt().isBefore(Instant.now())) {
            allocation.setStatus("EXPIRED");
            allocation.setUpdatedAt(Instant.now());
            allocationRepository.save(allocation);
            throw new HoldExpiredException("Seat hold " + holdReference + " has expired. Please re-initiate booking.");
        }

        allocation.setStatus("CONFIRMED");
        allocation.setUpdatedAt(Instant.now());
        return allocationRepository.save(allocation);
    }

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

        // Release segment occupancies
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
            Optional<SeatSegmentOccupancyEntity> occOpt = occupancyRepository.findByIdForUpdate(target.getSeatId());
            if (occOpt.isPresent()) {
                SeatSegmentOccupancyEntity row = occOpt.get();
                BitSet occupied = SeatSegmentOccupancy.fromByteArray(row.getOccupiedSegmentsBitmap());
                occupied.clear(target.getFromSegmentIndex(), target.getToSegmentIndexExclusive());
                row.setOccupiedSegmentsBitmap(occupied.toByteArray());
                row.setUpdatedAt(Instant.now());
                occupancyRepository.save(row);
            }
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

        // Attempt to lock and reserve new seat
        Optional<SeatSegmentOccupancyEntity> newSeatRowOpt = occupancyRepository.findByIdForUpdate(newSeat.seatId());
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

        // Release old seat
        if (target.getSeatId() != null) {
            Optional<SeatSegmentOccupancyEntity> oldSeatRowOpt = occupancyRepository.findByIdForUpdate(target.getSeatId());
            if (oldSeatRowOpt.isPresent()) {
                SeatSegmentOccupancyEntity oldRow = oldSeatRowOpt.get();
                BitSet oldOccupied = SeatSegmentOccupancy.fromByteArray(oldRow.getOccupiedSegmentsBitmap());
                oldOccupied.clear(target.getFromSegmentIndex(), target.getToSegmentIndexExclusive());
                oldRow.setOccupiedSegmentsBitmap(oldOccupied.toByteArray());
                oldRow.setUpdatedAt(Instant.now());
                occupancyRepository.save(oldRow);
            }
        }

        // Reserve new seat
        newOccupied.set(fromSegment, toSegment);
        newSeatRow.setOccupiedSegmentsBitmap(newOccupied.toByteArray());
        newSeatRow.setUpdatedAt(Instant.now());
        occupancyRepository.save(newSeatRow);

        // Update assignment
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

    private void releaseOccupanciesForAllocation(SeatAllocationEntity allocation) {
        List<SeatAllocationAssignmentEntity> assignments = assignmentRepository.findByAllocationId(allocation.getId());
        for (SeatAllocationAssignmentEntity a : assignments) {
            if ("CONFIRMED".equalsIgnoreCase(a.getStatus()) && a.getSeatId() != null) {
                Optional<SeatSegmentOccupancyEntity> rowOpt = occupancyRepository.findByIdForUpdate(a.getSeatId());
                if (rowOpt.isPresent()) {
                    SeatSegmentOccupancyEntity row = rowOpt.get();
                    BitSet occupied = SeatSegmentOccupancy.fromByteArray(row.getOccupiedSegmentsBitmap());
                    occupied.clear(a.getFromSegmentIndex(), a.getToSegmentIndexExclusive());
                    row.setOccupiedSegmentsBitmap(occupied.toByteArray());
                    row.setUpdatedAt(Instant.now());
                    occupancyRepository.save(row);
                }
            }
        }
    }
}
