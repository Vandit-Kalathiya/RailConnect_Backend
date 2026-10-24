package com.railconnect.train_catalog_service.allocation;

import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.AllocationQuality;
import com.railconnect.train_catalog_service.allocation.domain.BookingContext;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationPolicy;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationResult;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationAssignment;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import com.railconnect.train_catalog_service.allocation.entity.SeatSegmentOccupancyEntity;
import com.railconnect.train_catalog_service.allocation.exception.SeatClaimConflictException;
import com.railconnect.train_catalog_service.allocation.repository.SeatAllocationAssignmentRepository;
import com.railconnect.train_catalog_service.allocation.repository.SeatAllocationRepository;
import com.railconnect.train_catalog_service.allocation.repository.SeatSegmentOccupancyRepository;
import com.railconnect.train_catalog_service.allocation.reservation.ReservationResult;
import com.railconnect.train_catalog_service.allocation.reservation.ReservationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.time.LocalDate;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;

/**
 * Verifies the concurrency contract behind "first to book and pay wins".
 *
 * <p>Seats are claimed by compare-and-set on {@code seat_segment_occupancies.version} rather than
 * by locking a row or holding a seat. These tests assert that exactly one caller wins a contested
 * berth, that losers receive a definite conflict (never a second confirmation), and that a winning
 * claim mints no hold reference, because nothing is being held.
 */
class AllocationConcurrencyTests {

    private static final String SEAT_ID = "SEAT-SHARED";

    /** A seat row whose version advances on every successful claim, like the database does. */
    private static final class VersionedSeat {
        private final SeatSegmentOccupancyEntity entity;
        private long version = 0L;
        private BitSet occupied = new BitSet();

        VersionedSeat() {
            entity = new SeatSegmentOccupancyEntity(
                SEAT_ID, "T1", "OP1", LocalDate.now(), "SLEEPER", "C1", "S1", 1, "LOWER", "WINDOW",
                true, false, "SINGLE", new byte[0], Instant.now(), Instant.now()
            );
            entity.setVersion(0L);
        }

        SeatSegmentOccupancyEntity snapshot() {
            entity.setVersion(version);
            entity.setOccupiedSegmentsBitmap(occupied.toByteArray());
            return entity;
        }

        /** Mirrors the SQL: the update lands only when the version still matches. */
        synchronized boolean claim(long expectedVersion, byte[] claimedBitmap, BitSet claimedMask) {
            if (expectedVersion != version) {
                return false;
            }
            BitSet already = (BitSet) occupied.clone();
            already.and(claimedMask);
            if (!already.isEmpty()) {
                return false;
            }
            occupied = BitSet.valueOf(claimedBitmap);
            version++;
            return true;
        }
    }

    private SeatAllocationRequest buildRequest() {
        return new SeatAllocationRequest(
            "REQ-1", "J1", "T1", "OP1", LocalDate.now().plusDays(2),
            "ADI", "ST", 0, 4, List.of(), "SLEEPER", null, "G1",
            GroupAllocationPolicy.defaultPolicy(),
            BookingContext.simple("IDEM-1", "U1"), 1L
        );
    }

    private GroupAllocationResult buildProposal() {
        SeatCandidate seat = new SeatCandidate(SEAT_ID, "S1", "S1", 1, "SLEEPER", "LOWER", "WINDOW",
            true, false, "SINGLE", 100.0);
        PassengerAllocationAssignment assignment = PassengerAllocationAssignment.confirmed(
            "A-1", "P-1", seat, 0, 4, 100.0, Collections.emptyMap());
        return GroupAllocationResult.of(List.of(assignment), 100.0, AllocationQuality.EXCELLENT);
    }

    @Test
    @DisplayName("Concurrent contention: exactly one claimer wins the seat and the rest are told it is gone")
    void concurrentReservationContention() throws Exception {
        int threads = 10;
        VersionedSeat sharedSeat = new VersionedSeat();
        AtomicInteger wins = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        SeatSegmentOccupancyRepository occRepo = Mockito.mock(SeatSegmentOccupancyRepository.class);
        Mockito.when(occRepo.findAllById(any())).thenAnswer(inv -> List.of(sharedSeat.snapshot()));
        Mockito.when(occRepo.claimSegments(anyString(), anyLong(), any(byte[].class), any(byte[].class),
                any(byte[].class), any()))
            .thenAnswer(inv -> sharedSeat.claim(
                inv.getArgument(1),
                (byte[]) inv.getArgument(2),
                BitSet.valueOf((byte[]) inv.getArgument(3))
            ) ? 1 : 0);

        SeatAllocationRepository allocRepo = Mockito.mock(SeatAllocationRepository.class);
        SeatAllocationAssignmentRepository assignRepo = Mockito.mock(SeatAllocationAssignmentRepository.class);
        ReservationService service = new ReservationService(occRepo, allocRepo, assignRepo, new AllocationProperties());

        GroupAllocationResult proposal = buildProposal();
        SeatAllocationRequest request = buildRequest();

        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch startLatch = new CountDownLatch(1);

        List<Callable<String>> tasks = new java.util.ArrayList<>();
        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                startLatch.await();
                try {
                    ReservationResult res = service.reserveAtomically(proposal, request);
                    if (res.isSuccess()) {
                        wins.incrementAndGet();
                        return "WIN";
                    }
                    conflicts.incrementAndGet();
                    return "CONFLICT";
                } catch (SeatClaimConflictException raceLost) {
                    conflicts.incrementAndGet();
                    return "CONFLICT";
                }
            });
        }

        startLatch.countDown();
        List<Future<String>> futures = executor.invokeAll(tasks);
        for (Future<String> f : futures) {
            assertNotNull(f.get());
        }
        executor.shutdown();

        assertEquals(1, wins.get(), "Exactly one caller may win the contested berth");
        assertEquals(threads - 1, conflicts.get(), "Every other caller must be told the seat is gone");
    }

    @Test
    @DisplayName("A won claim holds nothing: no hold reference and no expiry are produced")
    void winningClaimHoldsNoSeat() {
        VersionedSeat sharedSeat = new VersionedSeat();

        SeatSegmentOccupancyRepository occRepo = Mockito.mock(SeatSegmentOccupancyRepository.class);
        Mockito.when(occRepo.findAllById(any())).thenReturn(List.of(sharedSeat.snapshot()));
        Mockito.when(occRepo.claimSegments(anyString(), anyLong(), any(byte[].class), any(byte[].class),
                any(byte[].class), any()))
            .thenReturn(1);

        SeatAllocationRepository allocRepo = Mockito.mock(SeatAllocationRepository.class);
        SeatAllocationAssignmentRepository assignRepo = Mockito.mock(SeatAllocationAssignmentRepository.class);
        ReservationService service = new ReservationService(occRepo, allocRepo, assignRepo, new AllocationProperties());

        ReservationResult result = service.reserveAtomically(buildProposal(), buildRequest());

        assertEquals(true, result.isSuccess(), "The claim should succeed");
        assertNull(result.holdReference(), "No seat is held, so no hold reference is issued");
        assertNull(result.expiresAt(), "Nothing expires, so no deadline is issued");
        assertEquals(List.of(SEAT_ID), result.reservedSeats());
    }

    @Test
    @DisplayName("A seat already taken is reported as a conflict, never a second confirmation")
    void lostRaceReportsConflict() {
        VersionedSeat sharedSeat = new VersionedSeat();
        // Simulate another checkout already taking the segments before this caller writes.
        sharedSeat.claim(0L, maskOf(0, 4).toByteArray(), maskOf(0, 4));

        SeatSegmentOccupancyRepository occRepo = Mockito.mock(SeatSegmentOccupancyRepository.class);
        Mockito.when(occRepo.findAllById(any())).thenReturn(List.of(sharedSeat.snapshot()));

        SeatAllocationRepository allocRepo = Mockito.mock(SeatAllocationRepository.class);
        SeatAllocationAssignmentRepository assignRepo = Mockito.mock(SeatAllocationAssignmentRepository.class);
        ReservationService service = new ReservationService(occRepo, allocRepo, assignRepo, new AllocationProperties());

        ReservationResult result = service.reserveAtomically(buildProposal(), buildRequest());

        assertEquals(false, result.isSuccess(), "A seat that is already taken must not be confirmed");
        assertEquals("CONFLICT", result.status());
    }

    @Test
    @DisplayName("Losing the write race aborts the claim so no partial booking survives")
    void lostWriteRaceThrowsConflict() {
        VersionedSeat sharedSeat = new VersionedSeat();

        SeatSegmentOccupancyRepository occRepo = Mockito.mock(SeatSegmentOccupancyRepository.class);
        // The read looks free, but by write time another transaction owns the seat.
        Mockito.when(occRepo.findAllById(any())).thenReturn(List.of(sharedSeat.snapshot()));
        Mockito.when(occRepo.claimSegments(anyString(), anyLong(), any(byte[].class), any(byte[].class),
                any(byte[].class), any()))
            .thenReturn(0);

        SeatAllocationRepository allocRepo = Mockito.mock(SeatAllocationRepository.class);
        SeatAllocationAssignmentRepository assignRepo = Mockito.mock(SeatAllocationAssignmentRepository.class);
        ReservationService service = new ReservationService(occRepo, allocRepo, assignRepo, new AllocationProperties());

        SeatClaimConflictException ex = org.junit.jupiter.api.Assertions.assertThrows(
            SeatClaimConflictException.class,
            () -> service.reserveAtomically(buildProposal(), buildRequest()));

        assertNotNull(ex.getMessage());
    }

    private static BitSet maskOf(int from, int toExclusive) {
        BitSet mask = new BitSet();
        mask.set(from, toExclusive);
        return mask;
    }
}
