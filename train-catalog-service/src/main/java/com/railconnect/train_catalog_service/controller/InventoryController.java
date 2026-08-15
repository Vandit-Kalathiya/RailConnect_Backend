package com.railconnect.train_catalog_service.controller;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.train_catalog_service.dto.AvailabilityResponse;
import com.railconnect.train_catalog_service.dto.ConfirmSeatRequest;
import com.railconnect.train_catalog_service.dto.ConfirmSeatResponse;
import com.railconnect.train_catalog_service.dto.HoldSeatRequest;
import com.railconnect.train_catalog_service.dto.HoldSeatResponse;
import com.railconnect.train_catalog_service.service.InventoryService;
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

@RestController
@RequestMapping("/api/v1")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/availability")
    public ResponseEntity<ApiResponse<AvailabilityResponse>> checkAvailability(
            @RequestParam String trainId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate travelDate,
            @RequestParam String travelClass,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        AvailabilityResponse response = inventoryService.checkAvailability(trainId, travelDate, travelClass);
        return ResponseEntity.ok(ApiResponse.success(response, "Seat availability retrieved successfully", correlationId));
    }

    @PostMapping("/inventory/hold")
    public ResponseEntity<ApiResponse<HoldSeatResponse>> holdSeats(
            @Valid @RequestBody HoldSeatRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        HoldSeatResponse response = inventoryService.holdSeat(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Seats held successfully", correlationId));
    }

    @PostMapping("/inventory/confirm")
    public ResponseEntity<ApiResponse<ConfirmSeatResponse>> confirmSeats(
            @Valid @RequestBody ConfirmSeatRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        ConfirmSeatResponse response = inventoryService.confirmSeat(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Seats confirmed successfully", correlationId));
    }

    @DeleteMapping("/inventory/hold/{holdReference}")
    public ResponseEntity<ApiResponse<Void>> releaseHold(
            @PathVariable String holdReference,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        inventoryService.releaseSeatHold(holdReference);
        return ResponseEntity.ok(ApiResponse.success(null, "Seat hold released successfully", correlationId));
    }
}
