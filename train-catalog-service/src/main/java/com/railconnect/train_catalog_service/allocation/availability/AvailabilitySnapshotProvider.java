package com.railconnect.train_catalog_service.allocation.availability;

import com.railconnect.train_catalog_service.allocation.entity.SeatSegmentOccupancyEntity;
import com.railconnect.train_catalog_service.allocation.repository.SeatSegmentOccupancyRepository;
import com.railconnect.train_catalog_service.entity.Coach;
import com.railconnect.train_catalog_service.entity.Inventory;
import com.railconnect.train_catalog_service.entity.Train;
import com.railconnect.train_catalog_service.repository.CoachRepository;
import com.railconnect.train_catalog_service.repository.InventoryRepository;
import com.railconnect.train_catalog_service.repository.TrainRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class AvailabilitySnapshotProvider {

    private static final Logger log = LoggerFactory.getLogger(AvailabilitySnapshotProvider.class);
    private static final String REDIS_AVAIL_KEY_PREFIX = "availability:";

    private final SeatSegmentOccupancyRepository occupancyRepository;
    private final CoachRepository coachRepository;
    private final TrainRepository trainRepository;
    private final InventoryRepository inventoryRepository;
    private final RedisTemplate<String, Object> redisTemplate;

    public AvailabilitySnapshotProvider(
        SeatSegmentOccupancyRepository occupancyRepository,
        CoachRepository coachRepository,
        TrainRepository trainRepository,
        InventoryRepository inventoryRepository,
        org.springframework.beans.factory.ObjectProvider<RedisTemplate<String, Object>> redisTemplateProvider
    ) {
        this.occupancyRepository = occupancyRepository;
        this.coachRepository = coachRepository;
        this.trainRepository = trainRepository;
        this.inventoryRepository = inventoryRepository;
        this.redisTemplate = redisTemplateProvider.getIfAvailable();
    }

    @Transactional
    public AvailabilitySnapshot build(String trainId, String trainOperationId, LocalDate travelDate, String travelClass) {
        List<SeatSegmentOccupancyEntity> entities = occupancyRepository.findByTrainOperationId(trainOperationId);

        if (entities.isEmpty()) {
            log.info("No seat occupancy records found for operationId {}. Initializing from coach catalog...", trainOperationId);
            entities = initializeOccupancyForOperation(trainId, trainOperationId, travelDate, travelClass);
        }

        Map<String, SeatSegmentOccupancy> occupancyBySeat = new ConcurrentHashMap<>();
        Map<String, List<String>> seatsByCoach = new HashMap<>();
        long maxVersion = 0;

        for (SeatSegmentOccupancyEntity e : entities) {
            BitSet bitSet = SeatSegmentOccupancy.fromByteArray(e.getOccupiedSegmentsBitmap());
            SeatSegmentOccupancy occupancy = new SeatSegmentOccupancy(
                e.getId(),
                e.getTrainOperationId(),
                e.getCoachNumber(),
                e.getSeatNumber(),
                e.getTravelClass(),
                e.getBerthType(),
                e.getSeatPosition(),
                e.isAccessible(),
                e.isNearLavatory(),
                e.getDeck(),
                bitSet,
                e.getVersion()
            );
            occupancyBySeat.put(e.getId(), occupancy);
            seatsByCoach.computeIfAbsent(e.getCoachNumber(), k -> new ArrayList<>()).add(e.getId());
            if (e.getVersion() > maxVersion) {
                maxVersion = e.getVersion();
            }
        }

        // Compute capacity by class
        Map<String, StatusCapacity> capacityByClass = computeCapacityByClass(trainId, travelDate, occupancyBySeat);

        return new AvailabilitySnapshot(
            trainOperationId,
            maxVersion,
            Collections.unmodifiableMap(occupancyBySeat),
            Collections.unmodifiableMap(seatsByCoach),
            Collections.unmodifiableMap(capacityByClass),
            Instant.now()
        );
    }

    private Map<String, StatusCapacity> computeCapacityByClass(
        String trainId, LocalDate travelDate, Map<String, SeatSegmentOccupancy> occupancyBySeat
    ) {
        Map<String, StatusCapacity> capacityMap = new HashMap<>();

        Map<String, Integer> freeCounts = new HashMap<>();
        Map<String, Integer> totalCounts = new HashMap<>();

        for (SeatSegmentOccupancy o : occupancyBySeat.values()) {
            String cls = o.travelClass();
            totalCounts.put(cls, totalCounts.getOrDefault(cls, 0) + 1);
            if (o.occupiedSegments().isEmpty()) {
                freeCounts.put(cls, freeCounts.getOrDefault(cls, 0) + 1);
            }
        }

        for (String cls : totalCounts.keySet()) {
            int confirmed = freeCounts.getOrDefault(cls, 0);
            int totalConf = totalCounts.getOrDefault(cls, 0);

            int rac = 10;
            int waitlist = 20;

            try {
                if (inventoryRepository != null && trainId != null && travelDate != null) {
                    var invOpt = inventoryRepository.findByTrainIdAndTravelDateAndTravelClass(trainId, travelDate, cls);
                    if (invOpt.isPresent()) {
                        Inventory inv = invOpt.get();
                        rac = inv.getRacAvailable();
                        waitlist = inv.getWaitlistAvailable();
                    }
                }
            } catch (Exception ex) {
                log.warn("Could not query legacy inventory for RAC/WL capacity: {}", ex.getMessage());
            }

            capacityMap.put(cls, new StatusCapacity(confirmed, totalConf, rac, 10, waitlist, 20, 0, 0));
        }

        return capacityMap;
    }

    private List<SeatSegmentOccupancyEntity> initializeOccupancyForOperation(
        String trainId, String trainOperationId, LocalDate travelDate, String travelClass
    ) {
        List<Coach> coaches = coachRepository.findByTrainId(trainId);
        List<SeatSegmentOccupancyEntity> created = new ArrayList<>();

        if (coaches.isEmpty()) {
            // Default fallback coaches if not configured
            coaches = createDefaultCoaches(trainId, travelClass);
        }

        Instant now = Instant.now();

        for (Coach coach : coaches) {
            int totalSeats = coach.getTotalSeats() > 0 ? coach.getTotalSeats() : 72;
            for (int s = 1; s <= totalSeats; s++) {
                String berthType = determineBerthType(coach.getTravelClass(), s);
                String position = determinePosition(coach.getTravelClass(), s);
                boolean isAccessible = (s == 1 || s == 2) && "LOWER".equals(berthType);
                boolean isNearLavatory = (s <= 4 || s >= totalSeats - 3);

                SeatSegmentOccupancyEntity entity = new SeatSegmentOccupancyEntity(
                    UUID.randomUUID().toString(),
                    trainId,
                    trainOperationId,
                    travelDate,
                    coach.getTravelClass(),
                    coach.getId(),
                    coach.getCoachNumber(),
                    s,
                    berthType,
                    position,
                    isAccessible,
                    isNearLavatory,
                    "SINGLE",
                    new byte[0],
                    now,
                    now
                );
                created.add(entity);
            }
        }

        return occupancyRepository.saveAll(created);
    }

    private List<Coach> createDefaultCoaches(String trainId, String travelClass) {
        List<Coach> list = new ArrayList<>();
        String cls = travelClass != null ? travelClass : "SLEEPER";
        Train train = null;
        if (trainRepository != null && trainId != null) {
            train = trainRepository.findById(trainId).orElse(null);
        }
        list.add(new Coach(UUID.randomUUID().toString(), train, "S1", cls, 72));
        list.add(new Coach(UUID.randomUUID().toString(), train, "S2", cls, 72));
        return list;
    }

    private String determineBerthType(String travelClass, int seatNumber) {
        if ("AC_CHAIR_CAR".equalsIgnoreCase(travelClass) || "EXECUTIVE_CHAIR_CAR".equalsIgnoreCase(travelClass) || "SECOND_SEATING".equalsIgnoreCase(travelClass)) {
            return "CHAIR";
        }
        int mod = seatNumber % 8;
        return switch (mod) {
            case 1, 4 -> "LOWER";
            case 2, 5 -> "MIDDLE";
            case 3, 6 -> "UPPER";
            case 7 -> "SIDE_LOWER";
            case 0 -> "SIDE_UPPER";
            default -> "LOWER";
        };
    }

    private String determinePosition(String travelClass, int seatNumber) {
        if ("AC_CHAIR_CAR".equalsIgnoreCase(travelClass) || "SECOND_SEATING".equalsIgnoreCase(travelClass)) {
            int mod = seatNumber % 6;
            return (mod == 1 || mod == 0) ? "WINDOW" : "AISLE";
        }
        int mod = seatNumber % 8;
        return (mod == 1 || mod == 4 || mod == 7) ? "WINDOW" : "AISLE";
    }
}
