package com.railconnect.notification_service.controller;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.common.dto.PageResponse;
import com.railconnect.common.dto.RealtimePushMessage;
import com.railconnect.notification_service.dto.NotificationDto;
import com.railconnect.notification_service.dto.RegisterDeviceTokenRequest;
import com.railconnect.notification_service.dto.SendNotificationRequest;
import com.railconnect.notification_service.service.NotificationService;
import com.railconnect.notification_service.service.RealtimePushService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final RealtimePushService realtimePushService;

    public NotificationController(NotificationService notificationService,
                                  RealtimePushService realtimePushService) {
        this.notificationService = notificationService;
        this.realtimePushService = realtimePushService;
    }

    @PostMapping("/send")
    public ResponseEntity<ApiResponse<NotificationDto>> sendNotification(
            @Valid @RequestBody SendNotificationRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        NotificationDto dto = notificationService.sendNotification(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dto, "Notification dispatched successfully", correlationId));
    }

    @PostMapping("/broadcast")
    public ResponseEntity<ApiResponse<Void>> broadcastMessage(
            @RequestBody RealtimePushMessage message,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        if ("ALERT".equalsIgnoreCase(message.getEventType())) {
            realtimePushService.broadcastAlert(message);
        } else {
            realtimePushService.broadcastAnnouncement(message);
        }
        return ResponseEntity.ok(ApiResponse.success(null, "Realtime announcement broadcasted successfully", correlationId));
    }

    @GetMapping("/inbox")
    public ResponseEntity<ApiResponse<PageResponse<NotificationDto>>> getInbox(
            @RequestHeader(SecurityConstants.USER_ID_HEADER) String userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        Page<NotificationDto> resultPage = notificationService.getUserInbox(userId, PageRequest.of(page, size));
        PageResponse<NotificationDto> pageResponse = PageResponse.of(
                resultPage.getContent(),
                resultPage.getNumber(),
                resultPage.getSize(),
                resultPage.getTotalElements(),
                resultPage.getTotalPages(),
                resultPage.isFirst(),
                resultPage.isLast()
        );
        return ResponseEntity.ok(ApiResponse.success(pageResponse, "Inbox retrieved successfully", correlationId));
    }

    @PutMapping("/{id}/read")
    public ResponseEntity<ApiResponse<Void>> markAsRead(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        notificationService.markAsRead(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Notification marked as read", correlationId));
    }

    @PostMapping("/device-token")
    public ResponseEntity<ApiResponse<Void>> registerDeviceToken(
            @RequestHeader(SecurityConstants.USER_ID_HEADER) String userId,
            @Valid @RequestBody RegisterDeviceTokenRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        notificationService.registerDeviceToken(userId, request);
        return ResponseEntity.ok(ApiResponse.success(null, "Device token registered successfully", correlationId));
    }
}
