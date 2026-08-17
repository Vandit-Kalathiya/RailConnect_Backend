package com.railconnect.user_service.controller;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.user_service.dto.CreateEmergencyContactRequest;
import com.railconnect.user_service.dto.EmergencyContactDto;
import com.railconnect.user_service.service.EmergencyContactService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/users/{userId}/emergency-contacts")
public class EmergencyContactController {

    private final EmergencyContactService contactService;

    public EmergencyContactController(EmergencyContactService contactService) {
        this.contactService = contactService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<EmergencyContactDto>> addEmergencyContact(
            @PathVariable String userId,
            @Valid @RequestBody CreateEmergencyContactRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        EmergencyContactDto dto = contactService.addEmergencyContact(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dto, "Emergency contact added successfully", correlationId));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<EmergencyContactDto>>> getEmergencyContacts(
            @PathVariable String userId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        List<EmergencyContactDto> list = contactService.getEmergencyContactsByUserId(userId);
        return ResponseEntity.ok(ApiResponse.success(list, "Emergency contacts retrieved successfully", correlationId));
    }

    @GetMapping("/{contactId}")
    public ResponseEntity<ApiResponse<EmergencyContactDto>> getEmergencyContactById(
            @PathVariable String userId,
            @PathVariable String contactId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        EmergencyContactDto dto = contactService.getEmergencyContactById(userId, contactId);
        return ResponseEntity.ok(ApiResponse.success(dto, "Emergency contact details retrieved successfully", correlationId));
    }

    @DeleteMapping("/{contactId}")
    public ResponseEntity<ApiResponse<Void>> deleteEmergencyContact(
            @PathVariable String userId,
            @PathVariable String contactId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        UserContext.requireOwnerOrAdmin(userId);
        contactService.deleteEmergencyContact(userId, contactId);
        return ResponseEntity.ok(ApiResponse.success(null, "Emergency contact removed successfully", correlationId));
    }
}

