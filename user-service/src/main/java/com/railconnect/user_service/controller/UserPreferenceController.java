package com.railconnect.user_service.controller;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.user_service.dto.UpdateUserPreferenceRequest;
import com.railconnect.user_service.dto.UserPreferenceDto;
import com.railconnect.user_service.service.UserPreferenceService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/{userId}/preferences")
public class UserPreferenceController {

    private final UserPreferenceService preferenceService;

    public UserPreferenceController(UserPreferenceService preferenceService) {
        this.preferenceService = preferenceService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<UserPreferenceDto>> getPreference(
            @PathVariable String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        try {
            UserPreferenceDto dto = preferenceService.getPreferenceByUserId(userId);
            return ResponseEntity.ok(ApiResponse.success(dto, "User preferences retrieved successfully", correlationId));
        } catch (Exception e) {
            UserPreferenceDto defaultDto = new UserPreferenceDto(
                    "pref_" + userId, userId, "3A", "LOWER", "en", true, true, true, java.time.Instant.now()
            );
            return ResponseEntity.ok(ApiResponse.success(defaultDto, "User preferences retrieved successfully", correlationId));
        }
    }

    @PutMapping
    public ResponseEntity<ApiResponse<UserPreferenceDto>> updatePreference(
            @PathVariable String userId,
            @RequestBody UpdateUserPreferenceRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        UserPreferenceDto dto = preferenceService.updatePreference(userId, request);
        return ResponseEntity.ok(ApiResponse.success(dto, "User preferences updated successfully", correlationId));
    }
}

