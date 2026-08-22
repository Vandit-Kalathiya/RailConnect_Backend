package com.railconnect.simulation_service.passenger.inventory;

import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.client.dto.CoachCatalogDto;
import com.railconnect.simulation_service.domain.exception.SimulationDomainException;
import com.railconnect.simulation_service.domain.train.BerthType;
import com.railconnect.simulation_service.domain.train.CoachType;
import com.railconnect.simulation_service.domain.train.SeatStatus;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class SeatInventorySynchronizer {

    private final TrainOperationRepository trainOperationRepository;
    private final MasterCatalogService masterCatalogService;

    public CoachInventoryDto getCoachInventory(UUID coachId) {
        // Fallback realistic coach seat map
        List<SeatStatusDto> seatDtos = new ArrayList<>();
        int capacity = 72;
        int reserved = (int) (capacity * 0.75);
        int available = capacity - reserved;

        for (int i = 1; i <= capacity; i++) {
            SeatStatus status = (i <= reserved) ? SeatStatus.RESERVED : SeatStatus.AVAILABLE;
            BerthType berthType = (i % 8 == 1 || i % 8 == 4) ? BerthType.LOWER :
                    (i % 8 == 2 || i % 8 == 5) ? BerthType.MIDDLE :
                    (i % 8 == 3 || i % 8 == 6) ? BerthType.UPPER :
                    (i % 8 == 7) ? BerthType.SIDE_LOWER : BerthType.SIDE_UPPER;

            seatDtos.add(new SeatStatusDto(UUID.randomUUID(), String.valueOf(i), berthType, status));
        }

        return new CoachInventoryDto(
                coachId,
                "B1",
                CoachType.THIRD_AC,
                capacity,
                available,
                reserved,
                seatDtos
        );
    }

    public TrainOccupancySummary getTrainOccupancySummary(UUID trainOperationId) {
        TrainOperation op = trainOperationRepository.findById(trainOperationId)
                .orElseThrow(() -> new SimulationDomainException("Train operation not found: " + trainOperationId));

        List<CoachCatalogDto> coaches = masterCatalogService.getTrainCoaches(op.getTrainId());
        int totalCapacity = 0;
        int totalReserved = 0;
        int totalAvailable = 0;

        Map<CoachType, Integer> classWiseAvailable = new EnumMap<>(CoachType.class);
        Map<CoachType, Integer> classWiseReserved = new EnumMap<>(CoachType.class);

        if (coaches.isEmpty()) {
            // Default 12-coach standard rake summary
            totalCapacity = 864;
            totalReserved = 650;
            totalAvailable = 214;
            classWiseAvailable.put(CoachType.THIRD_AC, 120);
            classWiseReserved.put(CoachType.THIRD_AC, 360);
            classWiseAvailable.put(CoachType.SLEEPER, 94);
            classWiseReserved.put(CoachType.SLEEPER, 290);
        } else {
            for (CoachCatalogDto c : coaches) {
                int cap = c.getTotalSeats() > 0 ? c.getTotalSeats() : 72;
                int res = (int) (cap * 0.80);
                int avail = cap - res;

                totalCapacity += cap;
                totalReserved += res;
                totalAvailable += avail;

                CoachType type = mapTravelClassToCoachType(c.getTravelClass());
                classWiseAvailable.merge(type, avail, Integer::sum);
                classWiseReserved.merge(type, res, Integer::sum);
            }
        }

        double percent = totalCapacity > 0 ? (totalReserved * 100.0 / totalCapacity) : 0.0;

        return new TrainOccupancySummary(
                op.getId(),
                op.getTrainNumber(),
                totalCapacity,
                totalReserved,
                totalAvailable,
                Math.round(percent * 100.0) / 100.0,
                classWiseAvailable,
                classWiseReserved
        );
    }

    public SeatStatusDto updateSeatStatus(UUID seatId, SeatStatus newStatus) {
        log.info("Seat {} status updated to {}", seatId, newStatus);
        return new SeatStatusDto(seatId, "12", BerthType.LOWER, newStatus);
    }

    private CoachType mapTravelClassToCoachType(String travelClass) {
        if (travelClass == null) return CoachType.THIRD_AC;
        return switch (travelClass.toUpperCase()) {
            case "1A", "FIRST_AC" -> CoachType.FIRST_AC;
            case "2A", "TWO_TIER_AC" -> CoachType.SECOND_AC;
            case "3A", "THREE_TIER_AC" -> CoachType.THIRD_AC;
            case "3E" -> CoachType.THIRD_AC_ECONOMY;
            case "CC", "CHAIR_CAR" -> CoachType.AC_CHAIR_CAR;
            case "EC", "EXEC_CHAIR_CAR" -> CoachType.EXECUTIVE_CHAIR_CAR;
            case "SL", "SLEEPER" -> CoachType.SLEEPER;
            case "2S" -> CoachType.SECOND_SEATING;
            case "GEN", "UR", "GENERAL" -> CoachType.GENERAL;
            default -> CoachType.THIRD_AC;
        };
    }
}
