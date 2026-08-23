package com.railconnect.train_catalog_service.controller;

import com.railconnect.common.annotation.RequireAdmin;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.train_catalog_service.dto.StationDto;
import com.railconnect.train_catalog_service.dto.TrainDto;
import com.railconnect.train_catalog_service.repository.CoachRepository;
import com.railconnect.train_catalog_service.repository.InventoryRepository;
import com.railconnect.train_catalog_service.repository.ScheduleRepository;
import com.railconnect.train_catalog_service.repository.StationRepository;
import com.railconnect.train_catalog_service.repository.TrainRepository;
import com.railconnect.train_catalog_service.service.StationService;
import com.railconnect.train_catalog_service.service.TrainService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/catalog")
@RequireAdmin
public class CatalogSeedController {

    private final StationService stationService;
    private final TrainService trainService;
    private final StationRepository stationRepository;
    private final TrainRepository trainRepository;
    private final ScheduleRepository scheduleRepository;
    private final CoachRepository coachRepository;
    private final InventoryRepository inventoryRepository;

    public CatalogSeedController(StationService stationService,
                                 TrainService trainService,
                                 StationRepository stationRepository,
                                 TrainRepository trainRepository,
                                 ScheduleRepository scheduleRepository,
                                 CoachRepository coachRepository,
                                 InventoryRepository inventoryRepository) {
        this.stationService = stationService;
        this.trainService = trainService;
        this.stationRepository = stationRepository;
        this.trainRepository = trainRepository;
        this.scheduleRepository = scheduleRepository;
        this.coachRepository = coachRepository;
        this.inventoryRepository = inventoryRepository;
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCatalogSummary(
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        Map<String, Object> summary = new HashMap<>();
        summary.put("stationsCount", stationRepository.count());
        summary.put("trainsCount", trainRepository.count());
        summary.put("schedulesCount", scheduleRepository.count());
        summary.put("coachesCount", coachRepository.count());
        summary.put("inventoriesCount", inventoryRepository.count());

        return ResponseEntity.ok(ApiResponse.success(summary, "Catalog summary retrieved successfully", correlationId));
    }

    @PostMapping("/seed/stations")
    public ResponseEntity<ApiResponse<Map<String, Object>>> seedStations(
            @RequestBody List<StationDto> stations,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<StationDto> saved = stationService.saveStationsBatch(stations);
        Map<String, Object> res = Map.of("processedStations", saved.size(), "status", "SUCCESS");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(res, "Stations seeded successfully", correlationId));
    }

    @PostMapping("/seed/trains")
    public ResponseEntity<ApiResponse<Map<String, Object>>> seedTrains(
            @RequestBody List<TrainDto> trains,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<TrainDto> saved = trainService.saveTrainsBatch(trains);
        Map<String, Object> res = Map.of("processedTrains", saved.size(), "status", "SUCCESS");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(res, "Trains seeded successfully", correlationId));
    }
}
