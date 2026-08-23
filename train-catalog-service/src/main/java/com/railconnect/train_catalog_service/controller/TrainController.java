package com.railconnect.train_catalog_service.controller;

import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.train_catalog_service.dto.CoachDto;
import com.railconnect.train_catalog_service.dto.ScheduleDto;
import com.railconnect.train_catalog_service.dto.TrainDto;
import com.railconnect.train_catalog_service.dto.TrainSearchResponse;
import com.railconnect.train_catalog_service.service.TrainService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/trains")
public class TrainController {

    private final TrainService trainService;

    public TrainController(TrainService trainService) {
        this.trainService = trainService;
    }

    @GetMapping("/all")
    public ResponseEntity<ApiResponse<List<TrainDto>>> getAllTrains(
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<TrainDto> allTrains = trainService.getAllTrains();
        return ResponseEntity.ok(ApiResponse.success(allTrains, "All trains retrieved successfully", correlationId));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<TrainSearchResponse>>> searchTrains(
            @RequestParam String origin,
            @RequestParam String destination,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate travelDate,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<TrainSearchResponse> results = trainService.searchTrains(origin, destination, travelDate);
        return ResponseEntity.ok(ApiResponse.success(results, "Trains searched successfully", correlationId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<TrainDto>> getTrainById(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        TrainDto dto = trainService.getTrainById(id);
        return ResponseEntity.ok(ApiResponse.success(dto, "Train details retrieved successfully", correlationId));
    }

    @GetMapping("/number/{trainNumber}")
    public ResponseEntity<ApiResponse<TrainDto>> getTrainByNumber(
            @PathVariable String trainNumber,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        TrainDto dto = trainService.getTrainByNumber(trainNumber);
        return ResponseEntity.ok(ApiResponse.success(dto, "Train details retrieved successfully", correlationId));
    }

    @GetMapping("/{id}/schedule")
    public ResponseEntity<ApiResponse<List<ScheduleDto>>> getTrainSchedule(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<ScheduleDto> schedule = trainService.getTrainSchedule(id);
        return ResponseEntity.ok(ApiResponse.success(schedule, "Train schedule retrieved successfully", correlationId));
    }

    @PostMapping
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<TrainDto>> createTrain(
            @RequestBody TrainDto trainDto,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        TrainDto created = trainService.createOrUpdateTrain(trainDto);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(created, "Train created/updated successfully", correlationId));
    }

    @PostMapping("/batch")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<List<TrainDto>>> createTrainsBatch(
            @RequestBody List<TrainDto> trainDtos,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<TrainDto> createdList = trainService.saveTrainsBatch(trainDtos);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(createdList, "Trains batch created successfully", correlationId));
    }

    @PostMapping("/{id}/schedules")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<List<ScheduleDto>>> saveSchedules(
            @PathVariable String id,
            @RequestBody List<ScheduleDto> schedules,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<ScheduleDto> saved = trainService.saveTrainSchedules(id, schedules);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(saved, "Train schedules saved successfully", correlationId));
    }

    @PostMapping("/{id}/coaches")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<List<CoachDto>>> saveCoaches(
            @PathVariable String id,
            @RequestBody List<CoachDto> coaches,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<CoachDto> saved = trainService.saveTrainCoaches(id, coaches);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(saved, "Train coaches saved successfully", correlationId));
    }

    @PostMapping("/{id}/inventories/generate")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<String>> generateInventory(
            @PathVariable String id,
            @RequestParam(defaultValue = "30") int days,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        trainService.generateRollingInventory(id, days);
        return ResponseEntity.ok(ApiResponse.success("Generated rolling inventories for " + days + " days", "Inventory generated successfully", correlationId));
    }
}
