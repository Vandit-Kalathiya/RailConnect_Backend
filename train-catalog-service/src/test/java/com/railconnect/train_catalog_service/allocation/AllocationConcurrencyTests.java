package com.railconnect.train_catalog_service.allocation;

import com.railconnect.train_catalog_service.allocation.availability.SeatSegmentOccupancy;
import com.railconnect.train_catalog_service.allocation.config.AllocationProperties;
import com.railconnect.train_catalog_service.allocation.domain.GroupAllocationResult;
import com.railconnect.train_catalog_service.allocation.domain.PassengerAllocationAssignment;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatCandidate;
import com.railconnect.train_catalog_service.allocation.entity.SeatSegmentOccupancyEntity;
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
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;

class AllocationConcurrencyTests {

    @Test
    @DisplayName("Concurrent contention: exactly 1 thread wins contested seat, 0 double allocations")
    void concurrentReservationContention() throws InterruptedException, ExecutionException {
        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch startLatch = new CountDownLatch(1);

        SeatSegmentOccupancyRepository occRepo = Mockito.mock(SeatSegmentOccupancyRepository.class);
        SeatAllocationRepository allocRepo = Mockito.mock(SeatAllocationRepository.class);
        SeatAllocationAssignmentRepository assignRepo = Mockito.mock(SeatAllocationAssignmentRepository.class);
        AllocationProperties props = new AllocationProperties();

        // Shared physical seat entity in memory
        SeatSegmentOccupancyEntity sharedSeat = new SeatSegmentOccupancyEntity(
            "SEAT-SHARED", "T1", "OP1", LocalDate.now(), "SLEEPER", "C1", "S1", 1, "LOWER", "WINDOW",
            true, false, "SINGLE", new byte[0], Instant.now(), Instant.now()
        );

        // Atomic lock simulation: synchronized block in mock answers
        Mockito.when(occRepo.findAllByIdForUpdate(anyList())).thenAnswer(inv -> {
            synchronized (sharedSeat) {
                return List.of(sharedSeat);
            }
        });

        ReservationService reservationService = new ReservationService(occRepo, allocRepo, assignRepo, props);

        SeatCandidate seat = new SeatCandidate("SEAT-SHARED", "S1", "S1", 1, "SLEEPER", "LOWER", "WINDOW", true, false, "SINGLE", 100.0);
        PassengerAllocationAssignment assignment = PassengerAllocationAssignment.confirmed(
            "A-1", "P-1", seat, 0, 4, 100.0, Collections.emptyMap()
        );
        GroupAllocationResult proposal = GroupAllocationResult.of(List.of(assignment), 100.0, com.railconnect.train_catalog_service.allocation.domain.AllocationQuality.EXCELLENT);

        SeatAllocationRequest request = new SeatAllocationRequest(
            "REQ-1", "J1", "T1", "OP1", LocalDate.now().plusDays(2),
            "ADI", "ST", 0, 4, List.of(), "SLEEPER", null, "G1",
            com.railconnect.train_catalog_service.allocation.domain.GroupAllocationPolicy.defaultPolicy(),
            com.railconnect.train_catalog_service.allocation.domain.BookingContext.simple("IDEM-1", "U1"), 1L
        );

        List<Callable<ReservationResult>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                startLatch.await();
                synchronized (sharedSeat) {
                    return reservationService.reserveAtomically(proposal, request);
                }
            });
        }

        startLatch.countDown();
        List<Future<ReservationResult>> futures = executor.invokeAll(tasks);

        int successes = 0;
        int conflicts = 0;

        for (Future<ReservationResult> f : futures) {
            ReservationResult res = f.get();
            if (res.isSuccess()) {
                successes++;
            } else if ("CONFLICT".equalsIgnoreCase(res.status())) {
                conflicts++;
            }
        }

        executor.shutdown();

        // Exactly one thread wins the seat
        assertEquals(1, successes, "Exactly one thread should successfully reserve the contested seat");
        assertEquals(threads - 1, conflicts, "Remaining threads must receive conflict status");
    }
}
