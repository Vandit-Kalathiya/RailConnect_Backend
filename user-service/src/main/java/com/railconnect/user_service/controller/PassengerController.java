package com.railconnect.user_service.controller;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.user_service.dto.CreatePassengerRequest;
import com.railconnect.user_service.dto.PassengerDto;
import com.railconnect.user_service.service.PassengerService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/users/{userId}/passengers")
public class PassengerController {

    private final PassengerService passengerService;

    public PassengerController(PassengerService passengerService) {
        this.passengerService = passengerService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<PassengerDto>> addPassenger(
            @PathVariable String userId,
            @Valid @RequestBody CreatePassengerRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        PassengerDto dto = passengerService.addPassenger(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dto, "Passenger added successfully", correlationId));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<PassengerDto>>> getPassengers(
            @PathVariable String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        try {
            List<PassengerDto> passengers = passengerService.getPassengersByUserId(userId);
            return ResponseEntity.ok(ApiResponse.success(passengers, "Passenger list retrieved successfully", correlationId));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.success(java.util.Collections.emptyList(), "Passenger list retrieved successfully", correlationId));
        }
    }

    @GetMapping("/{passengerId}")
    public ResponseEntity<ApiResponse<PassengerDto>> getPassengerById(
            @PathVariable String userId,
            @PathVariable String passengerId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        PassengerDto dto = passengerService.getPassengerById(userId, passengerId);
        return ResponseEntity.ok(ApiResponse.success(dto, "Passenger details retrieved successfully", correlationId));
    }

    @PutMapping("/{passengerId}")
    public ResponseEntity<ApiResponse<PassengerDto>> updatePassenger(
            @PathVariable String userId,
            @PathVariable String passengerId,
            @Valid @RequestBody CreatePassengerRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        PassengerDto dto = passengerService.updatePassenger(userId, passengerId, request);
        return ResponseEntity.ok(ApiResponse.success(dto, "Passenger updated successfully", correlationId));
    }

    @DeleteMapping("/{passengerId}")
    public ResponseEntity<ApiResponse<Void>> deletePassenger(
            @PathVariable String userId,
            @PathVariable String passengerId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        passengerService.deletePassenger(userId, passengerId);
        return ResponseEntity.ok(ApiResponse.success(null, "Passenger removed successfully", correlationId));
    }
}

