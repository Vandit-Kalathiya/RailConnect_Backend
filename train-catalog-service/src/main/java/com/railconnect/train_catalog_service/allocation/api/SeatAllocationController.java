package com.railconnect.train_catalog_service.allocation.api;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationRequest;
import com.railconnect.train_catalog_service.allocation.domain.SeatAllocationResult;
import com.railconnect.train_catalog_service.allocation.domain.SeatPreferenceProfile;
import jakarta.validation.Valid;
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

@RestController
@RequestMapping("/api/v1/seat-allocations")
public class SeatAllocationController {

    private final SeatAllocationFacade allocationFacade;

    public SeatAllocationController(SeatAllocationFacade allocationFacade) {
        this.allocationFacade = allocationFacade;
    }

    @PostMapping("/preview")
    public ResponseEntity<ApiResponse<SeatAllocationResult>> preview(
        @Valid @RequestBody SeatAllocationRequest request,
        @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId
    ) {
        SeatAllocationResult result = allocationFacade.preview(request);
        return ResponseEntity.ok(ApiResponse.success(result, "Seat allocation preview computed successfully", correlationId));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<SeatAllocationResult>> allocate(
        @Valid @RequestBody SeatAllocationRequest request,
        @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId
    ) {
        SeatAllocationResult result = allocationFacade.allocate(request);
        if (result.status().name().equals("FAILED")) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(ApiResponse.error(result.failureReason() != null ? result.failureReason() : "Allocation failed", correlationId));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.success(result, "Seats allocated and held successfully", correlationId));
    }

    @PostMapping("/confirm/{holdReference}")
    public ResponseEntity<ApiResponse<SeatAllocationResult>> confirm(
        @PathVariable String holdReference,
        @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId
    ) {
        SeatAllocationResult result = allocationFacade.confirm(holdReference);
        return ResponseEntity.ok(ApiResponse.success(result, "Seat allocation confirmed successfully", correlationId));
    }

    @PostMapping("/release/{holdReference}")
    public ResponseEntity<ApiResponse<Void>> release(
        @PathVariable String holdReference,
        @RequestParam(required = false, defaultValue = "USER_REQUESTED") String reason,
        @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId
    ) {
        allocationFacade.release(holdReference, reason);
        return ResponseEntity.ok(ApiResponse.success(null, "Seat allocation released successfully", correlationId));
    }

    @PostMapping("/{allocationId}/cancel-passenger/{passengerId}")
    public ResponseEntity<ApiResponse<Boolean>> cancelPassenger(
        @PathVariable String allocationId,
        @PathVariable String passengerId,
        @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId
    ) {
        boolean cancelled = allocationFacade.cancelPassenger(allocationId, passengerId);
        return ResponseEntity.ok(ApiResponse.success(cancelled, "Passenger cancelled successfully", correlationId));
    }

    @PostMapping("/{allocationId}/reallocate/{passengerId}")
    public ResponseEntity<ApiResponse<Boolean>> reallocate(
        @PathVariable String allocationId,
        @PathVariable String passengerId,
        @RequestBody(required = false) SeatPreferenceProfile newPrefs,
        @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId
    ) {
        boolean reallocated = allocationFacade.reallocate(allocationId, passengerId, newPrefs);
        return ResponseEntity.ok(ApiResponse.success(reallocated, "Reallocation attempted", correlationId));
    }
}
