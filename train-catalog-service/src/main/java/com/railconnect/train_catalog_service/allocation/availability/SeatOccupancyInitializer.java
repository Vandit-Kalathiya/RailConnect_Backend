package com.railconnect.train_catalog_service.allocation.availability;

import com.railconnect.train_catalog_service.allocation.entity.SeatSegmentOccupancyEntity;
import com.railconnect.train_catalog_service.allocation.repository.SeatSegmentOccupancyRepository;
import com.railconnect.train_catalog_service.entity.Coach;
import com.railconnect.train_catalog_service.entity.Train;
import com.railconnect.train_catalog_service.repository.CoachRepository;
import com.railconnect.train_catalog_service.repository.TrainRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class SeatOccupancyInitializer {

    private static final Logger log = LoggerFactory.getLogger(SeatOccupancyInitializer.class);

    private final SeatSegmentOccupancyRepository occupancyRepository;
    private final CoachRepository coachRepository;
    private final TrainRepository trainRepository;

    public SeatOccupancyInitializer(
        SeatSegmentOccupancyRepository occupancyRepository,
        CoachRepository coachRepository,
        TrainRepository trainRepository
    ) {
        this.occupancyRepository = occupancyRepository;
        this.coachRepository = coachRepository;
        this.trainRepository = trainRepository;
    }

    public String resolveTrainId(String trainId, String trainOperationId) {
        if (trainRepository == null) {
            return trainId;
        }
        if (trainId != null && trainRepository.existsById(trainId)) {
            return trainId;
        }
        if (trainId != null) {
            String candidateNumber = trainId.startsWith("TO-") ? trainId.substring(3) : trainId;
            var trainOpt = trainRepository.findByTrainNumber(candidateNumber);
            if (trainOpt.isPresent()) {
                return trainOpt.get().getId();
            }
        }
        if (trainOperationId != null && trainOperationId.startsWith("TO-")) {
            var opTrainOpt = trainRepository.findByTrainNumber(trainOperationId.substring(3));
            if (opTrainOpt.isPresent()) {
                return opTrainOpt.get().getId();
            }
        }
        return trainId;
    }

    @Transactional
    public List<SeatSegmentOccupancyEntity> initializeOccupancyForOperation(
        String trainId, String trainOperationId, LocalDate travelDate, String travelClass
    ) {
        List<SeatSegmentOccupancyEntity> existing = occupancyRepository.findByTrainOperationId(trainOperationId);
        if (!existing.isEmpty()) {
            return existing;
        }

        String resolvedTrainId = resolveTrainId(trainId, trainOperationId);
        List<Coach> coaches = coachRepository.findByTrainId(resolvedTrainId);

        if (coaches.isEmpty()) {
            coaches = createDefaultCoaches(resolvedTrainId, travelClass);
        }

        Map<String, Coach> uniqueCoaches = new LinkedHashMap<>();
        for (Coach c : coaches) {
            if (c.getCoachNumber() != null && !uniqueCoaches.containsKey(c.getCoachNumber())) {
                uniqueCoaches.put(c.getCoachNumber(), c);
            }
        }

        List<SeatSegmentOccupancyEntity> created = new ArrayList<>();
        Instant now = Instant.now();

        for (Coach coach : uniqueCoaches.values()) {
            int totalSeats = coach.getTotalSeats() > 0 ? coach.getTotalSeats() : 72;
            for (int s = 1; s <= totalSeats; s++) {
                String berthType = determineBerthType(coach.getTravelClass(), s);
                String position = determinePosition(coach.getTravelClass(), s);
                boolean isAccessible = (s == 1 || s == 2) && "LOWER".equals(berthType);
                boolean isNearLavatory = (s <= 4 || s >= totalSeats - 3);

                SeatSegmentOccupancyEntity entity = new SeatSegmentOccupancyEntity(
                    UUID.randomUUID().toString(),
                    resolvedTrainId != null ? resolvedTrainId : trainId,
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

        try {
            return occupancyRepository.saveAll(created);
        } catch (DataIntegrityViolationException ex) {
            log.warn("Concurrent initialization conflict for trainOperationId {}: {}. Fetching existing committed records.",
                trainOperationId, ex.getMessage());
            List<SeatSegmentOccupancyEntity> committed = occupancyRepository.findByTrainOperationId(trainOperationId);
            if (!committed.isEmpty()) {
                return committed;
            }
            throw ex;
        }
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
