package com.railconnect.train_catalog_service.controller;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.train_catalog_service.dto.ScheduleDto;
import com.railconnect.train_catalog_service.dto.TrainDto;
import com.railconnect.train_catalog_service.dto.TrainSearchResponse;
import com.railconnect.train_catalog_service.service.TrainService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
}
