package com.railconnect.train_catalog_service.controller;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.train_catalog_service.dto.WaitlistStatusResponse;
import com.railconnect.train_catalog_service.service.WaitlistService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class WaitlistController {

    private final WaitlistService waitlistService;

    public WaitlistController(WaitlistService waitlistService) {
        this.waitlistService = waitlistService;
    }

    @GetMapping("/waitlist/{pnr}")
    public ResponseEntity<ApiResponse<WaitlistStatusResponse>> getWaitlistStatus(
            @PathVariable String pnr,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        WaitlistStatusResponse response = waitlistService.getWaitlistStatusByPnr(pnr);
        return ResponseEntity.ok(ApiResponse.success(response, "Waitlist status retrieved successfully", correlationId));
    }

    @GetMapping("/rac/{pnr}")
    public ResponseEntity<ApiResponse<WaitlistStatusResponse>> getRacStatus(
            @PathVariable String pnr,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        WaitlistStatusResponse response = waitlistService.getRacStatusByPnr(pnr);
        return ResponseEntity.ok(ApiResponse.success(response, "RAC status retrieved successfully", correlationId));
    }
}
