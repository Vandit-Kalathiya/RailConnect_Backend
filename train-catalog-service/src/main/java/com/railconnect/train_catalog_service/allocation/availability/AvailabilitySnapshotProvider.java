package com.railconnect.train_catalog_service.allocation.availability;

import com.railconnect.train_catalog_service.allocation.entity.SeatSegmentOccupancyEntity;
import com.railconnect.train_catalog_service.allocation.repository.SeatSegmentOccupancyRepository;
import com.railconnect.train_catalog_service.entity.Coach;
import com.railconnect.train_catalog_service.entity.Inventory;
import com.railconnect.train_catalog_service.repository.CoachRepository;
import com.railconnect.train_catalog_service.repository.InventoryRepository;
import com.railconnect.train_catalog_service.repository.TrainRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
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
    private final SeatOccupancyInitializer occupancyInitializer;
    private final RedisTemplate<String, Object> redisTemplate;

    @Autowired
    public AvailabilitySnapshotProvider(
        SeatSegmentOccupancyRepository occupancyRepository,
        CoachRepository coachRepository,
        TrainRepository trainRepository,
        InventoryRepository inventoryRepository,
        SeatOccupancyInitializer occupancyInitializer,
        org.springframework.beans.factory.ObjectProvider<RedisTemplate<String, Object>> redisTemplateProvider
    ) {
        this.occupancyRepository = occupancyRepository;
        this.coachRepository = coachRepository;
        this.trainRepository = trainRepository;
        this.inventoryRepository = inventoryRepository;
        this.occupancyInitializer = occupancyInitializer != null
            ? occupancyInitializer
            : new SeatOccupancyInitializer(occupancyRepository, coachRepository, trainRepository);
        this.redisTemplate = redisTemplateProvider != null ? redisTemplateProvider.getIfAvailable() : null;
    }

    public AvailabilitySnapshotProvider(
        SeatSegmentOccupancyRepository occupancyRepository,
        CoachRepository coachRepository,
        TrainRepository trainRepository,
        InventoryRepository inventoryRepository,
        org.springframework.beans.factory.ObjectProvider<RedisTemplate<String, Object>> redisTemplateProvider
    ) {
        this(
            occupancyRepository,
            coachRepository,
            trainRepository,
            inventoryRepository,
            new SeatOccupancyInitializer(occupancyRepository, coachRepository, trainRepository),
            redisTemplateProvider
        );
    }

    public AvailabilitySnapshot build(String trainId, String trainOperationId, LocalDate travelDate, String travelClass) {
        List<SeatSegmentOccupancyEntity> entities = occupancyRepository.findByTrainOperationId(trainOperationId);

        if (entities.isEmpty()) {
            entities = safelyInitializeOccupancy(trainId, trainOperationId, travelDate, travelClass);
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

        String resolvedTrainId = occupancyInitializer.resolveTrainId(trainId, trainOperationId);
        Map<String, StatusCapacity> capacityByClass = computeCapacityByClass(resolvedTrainId, travelDate, occupancyBySeat);

        return new AvailabilitySnapshot(
            trainOperationId,
            maxVersion,
            Collections.unmodifiableMap(occupancyBySeat),
            Collections.unmodifiableMap(seatsByCoach),
            Collections.unmodifiableMap(capacityByClass),
            Instant.now()
        );
    }

    private List<SeatSegmentOccupancyEntity> safelyInitializeOccupancy(
        String trainId, String trainOperationId, LocalDate travelDate, String travelClass
    ) {
        String lockKey = "lock:seat_init:" + trainOperationId;
        String lockToken = UUID.randomUUID().toString();
        boolean redisLockAcquired = false;

        try {
            if (redisTemplate != null) {
                try {
                    Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, lockToken, Duration.ofSeconds(10));
                    redisLockAcquired = Boolean.TRUE.equals(acquired);
                } catch (Exception e) {
                    log.debug("Redis lock acquisition skipped or failed: {}", e.getMessage());
                }
            }

            synchronized (("SEAT_INIT_" + trainOperationId).intern()) {
                List<SeatSegmentOccupancyEntity> existing = occupancyRepository.findByTrainOperationId(trainOperationId);
                if (!existing.isEmpty()) {
                    return existing;
                }
                log.info("No seat occupancy records found for operationId {}. Initializing from coach catalog...", trainOperationId);
                return occupancyInitializer.initializeOccupancyForOperation(trainId, trainOperationId, travelDate, travelClass);
            }
        } finally {
            if (redisLockAcquired && redisTemplate != null) {
                try {
                    Object currentVal = redisTemplate.opsForValue().get(lockKey);
                    if (lockToken.equals(currentVal)) {
                        redisTemplate.delete(lockKey);
                    }
                } catch (Exception e) {
                    log.debug("Failed to release Redis lock for {}: {}", lockKey, e.getMessage());
                }
            }
        }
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
}
