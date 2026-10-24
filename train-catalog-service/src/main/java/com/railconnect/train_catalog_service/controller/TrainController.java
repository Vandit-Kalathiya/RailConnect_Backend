package com.railconnect.train_catalog_service.controller;

import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.train_catalog_service.dto.CoachDto;
import com.railconnect.train_catalog_service.dto.CreateFullTrainRequest;
import com.railconnect.train_catalog_service.dto.FullTrainResponse;
import com.railconnect.train_catalog_service.dto.RakeTemplateDto;
import com.railconnect.train_catalog_service.dto.ScheduleDto;
import com.railconnect.train_catalog_service.dto.TrainDto;
import com.railconnect.train_catalog_service.dto.TrainSearchResponse;
import com.railconnect.train_catalog_service.service.TrainService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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

    @GetMapping("/{id}/coaches")
    public ResponseEntity<ApiResponse<List<CoachDto>>> getTrainCoaches(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<CoachDto> coaches = trainService.getTrainCoaches(id);
        return ResponseEntity.ok(ApiResponse.success(coaches, "Train coaches retrieved successfully", correlationId));
    }

    @GetMapping("/{id}/full")
    public ResponseEntity<ApiResponse<FullTrainResponse>> getFullTrain(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        FullTrainResponse response = trainService.getFullTrain(id);
        return ResponseEntity.ok(ApiResponse.success(response, "Full train profile retrieved successfully", correlationId));
    }

    @GetMapping("/rake-templates")
    public ResponseEntity<ApiResponse<List<RakeTemplateDto>>> getRakeTemplates(
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<RakeTemplateDto> templates = trainService.getRakeTemplates();
        return ResponseEntity.ok(ApiResponse.success(templates, "Standard rake templates retrieved successfully", correlationId));
    }

    @GetMapping("/rake-templates/{code}")
    public ResponseEntity<ApiResponse<RakeTemplateDto>> getRakeTemplate(
            @PathVariable String code,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        RakeTemplateDto template = trainService.getRakeTemplate(code);
        return ResponseEntity.ok(ApiResponse.success(template, "Rake template retrieved successfully", correlationId));
    }

    // =========================================================================
    // Admin Mutation Endpoints
    // =========================================================================

    @PostMapping("/full")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<FullTrainResponse>> createFullTrain(
            @Valid @RequestBody CreateFullTrainRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        FullTrainResponse response = trainService.createFullTrain(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, response.getStatusMessage(), correlationId));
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

    @PostMapping("/{id}/rake-template/{code}")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<List<CoachDto>>> applyRakeTemplate(
            @PathVariable String id,
            @PathVariable String code,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<CoachDto> saved = trainService.applyRakeTemplate(id, code);
        return ResponseEntity.ok(ApiResponse.success(saved, "Applied rake template " + code + " to train", correlationId));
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

    @DeleteMapping("/{id}")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<Void>> deleteTrain(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        trainService.deleteTrain(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Train deleted successfully", correlationId));
    }
}
