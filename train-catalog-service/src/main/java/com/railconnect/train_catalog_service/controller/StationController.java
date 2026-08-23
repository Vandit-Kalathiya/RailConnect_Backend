package com.railconnect.train_catalog_service.controller;

import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.train_catalog_service.dto.StationDto;
import com.railconnect.train_catalog_service.service.StationService;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/stations")
public class StationController {

    private final StationService stationService;

    public StationController(StationService stationService) {
        this.stationService = stationService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<StationDto>>> getAllStations(
            @RequestParam(required = false) String city,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<StationDto> stations = city != null
                ? stationService.searchStationsByCity(city)
                : stationService.getAllStations();
        return ResponseEntity.ok(ApiResponse.success(stations, "Stations retrieved successfully", correlationId));
    }

    @GetMapping("/{code}")
    public ResponseEntity<ApiResponse<StationDto>> getStationByCode(
            @PathVariable String code,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        StationDto dto = stationService.getStationByCode(code);
        return ResponseEntity.ok(ApiResponse.success(dto, "Station retrieved successfully", correlationId));
    }

    @PostMapping
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<StationDto>> createStation(
            @RequestBody StationDto stationDto,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        StationDto created = stationService.createOrUpdateStation(stationDto);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(created, "Station created/updated successfully", correlationId));
    }

    @PostMapping("/batch")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR})
    public ResponseEntity<ApiResponse<List<StationDto>>> createStationsBatch(
            @RequestBody List<StationDto> stationDtos,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<StationDto> createdList = stationService.saveStationsBatch(stationDtos);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(createdList, "Stations batch processed successfully", correlationId));
    }
}
