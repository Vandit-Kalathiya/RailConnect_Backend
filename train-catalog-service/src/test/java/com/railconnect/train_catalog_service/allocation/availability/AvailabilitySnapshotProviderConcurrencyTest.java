package com.railconnect.train_catalog_service.allocation.availability;

import com.railconnect.train_catalog_service.allocation.entity.SeatSegmentOccupancyEntity;
import com.railconnect.train_catalog_service.allocation.repository.SeatSegmentOccupancyRepository;
import com.railconnect.train_catalog_service.entity.Coach;
import com.railconnect.train_catalog_service.entity.Train;
import com.railconnect.train_catalog_service.repository.CoachRepository;
import com.railconnect.train_catalog_service.repository.InventoryRepository;
import com.railconnect.train_catalog_service.repository.TrainRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class AvailabilitySnapshotProviderConcurrencyTest {

    private SeatSegmentOccupancyRepository occupancyRepository;
    private CoachRepository coachRepository;
    private TrainRepository trainRepository;
    private InventoryRepository inventoryRepository;
    private SeatOccupancyInitializer occupancyInitializer;
    private AvailabilitySnapshotProvider snapshotProvider;

    @BeforeEach
    void setUp() {
        occupancyRepository = Mockito.mock(SeatSegmentOccupancyRepository.class);
        coachRepository = Mockito.mock(CoachRepository.class);
        trainRepository = Mockito.mock(TrainRepository.class);
        inventoryRepository = Mockito.mock(InventoryRepository.class);

        occupancyInitializer = new SeatOccupancyInitializer(
            occupancyRepository,
            coachRepository,
            trainRepository
        );

        snapshotProvider = new AvailabilitySnapshotProvider(
            occupancyRepository,
            coachRepository,
            trainRepository,
            inventoryRepository,
            occupancyInitializer,
            null
        );
    }

    @Test
    @DisplayName("Multiple threads concurrently requesting uninitialized snapshot all succeed without duplicates")
    void concurrentBuildCallsDoNotThrowDuplicateKeyErrors() throws Exception {
        String trainId = "T-VB-20902";
        String opId = "TO-20902";
        LocalDate date = LocalDate.now().plusDays(1);
        String travelClass = "EXECUTIVE_CHAIR_CAR";

        Train train = new Train();
        train.setId(trainId);
        train.setTrainNumber("20902");

        when(trainRepository.findById(trainId)).thenReturn(Optional.of(train));
        when(trainRepository.findByTrainNumber("20902")).thenReturn(Optional.of(train));

        List<Coach> coaches = List.of(
            new Coach(UUID.randomUUID().toString(), train, "E1", "EXECUTIVE_CHAIR_CAR", 52),
            new Coach(UUID.randomUUID().toString(), train, "C1", "AC_CHAIR_CAR", 78)
        );
        when(coachRepository.findByTrainId(trainId)).thenReturn(coaches);

        // Atomic in-memory occupancy store to simulate PostgreSQL committed state
        List<SeatSegmentOccupancyEntity> dbStore = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger saveAllInvocationCount = new AtomicInteger(0);

        when(occupancyRepository.findByTrainOperationId(opId)).thenAnswer(inv -> new ArrayList<>(dbStore));

        when(occupancyRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<SeatSegmentOccupancyEntity> entities = inv.getArgument(0);
            saveAllInvocationCount.incrementAndGet();
            synchronized (dbStore) {
                if (dbStore.isEmpty()) {
                    dbStore.addAll(entities);
                    return new ArrayList<>(dbStore);
                } else {
                    throw new DataIntegrityViolationException(
                        "ERROR: duplicate key value violates unique constraint \"uq_seat_op_coach_seat\" " +
                        "Key (train_operation_id, coach_number, seat_number)=(TO-20902, E1, 1) already exists."
                    );
                }
            }
        });

        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);

        List<Callable<AvailabilitySnapshot>> tasks = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            tasks.add(() -> {
                readyLatch.countDown();
                startLatch.await(5, TimeUnit.SECONDS);
                return snapshotProvider.build(trainId, opId, date, travelClass);
            });
        }

        List<Future<AvailabilitySnapshot>> futures = new ArrayList<>();
        for (Callable<AvailabilitySnapshot> t : tasks) {
            futures.add(executor.submit(t));
        }

        readyLatch.await(5, TimeUnit.SECONDS);
        startLatch.countDown(); // Launch all threads at the exact same instant

        for (Future<AvailabilitySnapshot> f : futures) {
            AvailabilitySnapshot snapshot = f.get(5, TimeUnit.SECONDS);
            assertNotNull(snapshot);
            assertEquals(opId, snapshot.trainOperationId());
            assertEquals(52 + 78, snapshot.occupancyBySeat().size());
            assertTrue(snapshot.seatsByCoach().containsKey("E1"));
            assertTrue(snapshot.seatsByCoach().containsKey("C1"));
        }

        executor.shutdown();
        assertEquals(1, saveAllInvocationCount.get(), "saveAll should be called exactly once due to safe locking");
    }

    @Test
    @DisplayName("SeatOccupancyInitializer recovers gracefully when DataIntegrityViolationException is thrown")
    void initializerRecoversFromConstraintViolation() {
        String trainId = "T-1";
        String opId = "TO-100";
        LocalDate date = LocalDate.now();

        List<SeatSegmentOccupancyEntity> committedList = List.of(
            new SeatSegmentOccupancyEntity(
                "id-1", trainId, opId, date, "SLEEPER", "c-1", "S1", 1,
                "LOWER", "WINDOW", false, false, "SINGLE", new byte[0], Instant.now(), Instant.now()
            )
        );

        when(occupancyRepository.findByTrainOperationId(opId))
            .thenReturn(Collections.emptyList()) // First check in initializeOccupancyForOperation is empty
            .thenReturn(committedList);          // Check after catching DataIntegrityViolationException returns committed

        when(occupancyRepository.saveAll(anyList())).thenThrow(
            new DataIntegrityViolationException("uq_seat_op_coach_seat duplicate")
        );

        List<SeatSegmentOccupancyEntity> result = occupancyInitializer.initializeOccupancyForOperation(
            trainId, opId, date, "SLEEPER"
        );

        assertEquals(1, result.size());
        assertEquals("id-1", result.get(0).getId());
    }

    @Test
    @DisplayName("SeatOccupancyInitializer deduplicates coaches with same coach number within the train")
    void deduplicatesCoachesWithSameCoachNumber() {
        String trainId = "T-DUP";
        String opId = "TO-DUP";
        LocalDate date = LocalDate.now();

        Train train = new Train();
        train.setId(trainId);

        when(trainRepository.findById(trainId)).thenReturn(Optional.of(train));

        // Two coaches with coach_number E1 in database
        List<Coach> dupCoaches = List.of(
            new Coach("c-1", train, "E1", "EXECUTIVE_CHAIR_CAR", 52),
            new Coach("c-2", train, "E1", "EXECUTIVE_CHAIR_CAR", 52)
        );
        when(coachRepository.findByTrainId(trainId)).thenReturn(dupCoaches);

        when(occupancyRepository.findByTrainOperationId(opId)).thenReturn(Collections.emptyList());

        AtomicInteger totalSaved = new AtomicInteger(0);
        when(occupancyRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<SeatSegmentOccupancyEntity> list = inv.getArgument(0);
            totalSaved.set(list.size());
            return list;
        });

        List<SeatSegmentOccupancyEntity> res = occupancyInitializer.initializeOccupancyForOperation(
            trainId, opId, date, "EXECUTIVE_CHAIR_CAR"
        );

        assertEquals(52, totalSaved.get(), "Should only create 52 seats for E1, not 104");
        assertEquals(52, res.size());
    }

    @Test
    @DisplayName("SeatOccupancyInitializer resolves train ID when trainNumber or trainOperationId is provided")
    void resolvesTrainIdIntelligently() {
        Train train = new Train();
        train.setId("uuid-real-train");
        train.setTrainNumber("20902");

        when(trainRepository.existsById("uuid-real-train")).thenReturn(true);
        when(trainRepository.existsById("TO-20902")).thenReturn(false);
        when(trainRepository.existsById("20902")).thenReturn(false);
        when(trainRepository.findByTrainNumber("20902")).thenReturn(Optional.of(train));

        assertEquals("uuid-real-train", occupancyInitializer.resolveTrainId("uuid-real-train", "TO-20902"));
        assertEquals("uuid-real-train", occupancyInitializer.resolveTrainId("TO-20902", "TO-20902"));
        assertEquals("uuid-real-train", occupancyInitializer.resolveTrainId("20902", "TO-20902"));
    }
}
