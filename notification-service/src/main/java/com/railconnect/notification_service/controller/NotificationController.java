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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private static final Logger log = LoggerFactory.getLogger(NotificationController.class);

    private final NotificationService notificationService;
    private final RealtimePushService realtimePushService;

    public NotificationController(NotificationService notificationService,
                                  RealtimePushService realtimePushService) {
        this.notificationService = notificationService;
        this.realtimePushService = realtimePushService;
    }

    @PostMapping("/send")
    @com.railconnect.common.annotation.RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_SUPPORT, SecurityConstants.ROLE_SYSTEM})
    public ResponseEntity<ApiResponse<NotificationDto>> sendNotification(
            @Valid @RequestBody SendNotificationRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        NotificationDto dto = notificationService.sendNotification(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dto, "Notification dispatched successfully", correlationId));
    }

    @PostMapping("/broadcast")
    @com.railconnect.common.annotation.RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_SYSTEM})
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
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader);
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

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getUnreadCount(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader);
        long count = notificationService.getUnreadCount(userId);
        return ResponseEntity.ok(ApiResponse.success(Map.of("unreadCount", count), "Unread notification count retrieved", correlationId));
    }

    /**
     * Gap recovery for the real-time channel.
     *
     * <p>Called by the client immediately after a WebSocket (re)connect to fetch anything that
     * was published while the socket was down. This is what makes the socket safe to lose: the
     * real-time path is a latency optimization, and this endpoint is the correctness backstop.
     *
     * @param since ISO-8601 instant of the newest notification the client already holds;
     *              omit to fetch the most recent window.
     */
    @GetMapping("/sync")
    public ResponseEntity<ApiResponse<List<NotificationDto>>> syncSince(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestParam(required = false) String since,
            @RequestParam(defaultValue = "100") int limit,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader);

        Instant sinceInstant = null;
        if (since != null && !since.isBlank()) {
            try {
                sinceInstant = Instant.parse(since.trim());
            } catch (DateTimeParseException ex) {
                // A malformed cursor must not fail the whole sync — fall back to the recent window
                // so the client still converges instead of showing stale data indefinitely.
                log.warn(">> [NOTIFICATION SYNC] Ignoring unparseable 'since' cursor '{}': {}", since, ex.getMessage());
            }
        }

        List<NotificationDto> missed = notificationService.getNotificationsSince(userId, sinceInstant, limit);
        return ResponseEntity.ok(ApiResponse.success(missed,
                "Missed notifications retrieved successfully", correlationId));
    }

    /**
     * Presence/delivery diagnostics for the real-time channel.
     *
     * <p>Answers the operational question "is this user actually connected?" without shelling
     * into the box. Without it, a silent real-time failure is indistinguishable from a user
     * simply having no new notifications.
     */
    @GetMapping("/realtime/status")
    @com.railconnect.common.annotation.RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_OPERATOR, SecurityConstants.ROLE_SYSTEM})
    public ResponseEntity<ApiResponse<Map<String, Object>>> getRealtimeStatus(
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        return ResponseEntity.ok(ApiResponse.success(
                realtimePushService.presenceSnapshot(),
                "Realtime channel status retrieved", correlationId));
    }

    @PutMapping("/{id}/read")
    public ResponseEntity<ApiResponse<NotificationDto>> markAsRead(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = com.railconnect.common.context.UserContext.isAuthenticated() ? com.railconnect.common.context.UserContext.getUserId() : userIdHeader;
        NotificationDto dto = notificationService.markAsRead(id, userId);
        return ResponseEntity.ok(ApiResponse.success(dto, "Notification marked as read", correlationId));
    }

    @PutMapping({"/read-all", "/mark-all-read"})
    public ResponseEntity<ApiResponse<Map<String, Integer>>> markAllAsRead(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader);
        int updatedCount = notificationService.markAllAsRead(userId);
        return ResponseEntity.ok(ApiResponse.success(Map.of("updatedCount", updatedCount), "All notifications marked as read", correlationId));
    }

    @DeleteMapping("/clear-read")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> clearReadNotifications(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader);
        int deletedCount = notificationService.clearReadNotifications(userId);
        return ResponseEntity.ok(ApiResponse.success(Map.of("deletedCount", deletedCount), "Read notifications cleared successfully", correlationId));
    }

    @DeleteMapping("/clear-all")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> clearAllNotifications(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader);
        int deletedCount = notificationService.clearAllNotifications(userId);
        return ResponseEntity.ok(ApiResponse.success(Map.of("deletedCount", deletedCount), "All notifications cleared successfully", correlationId));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteNotification(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader);
        notificationService.deleteNotification(id, userId);
        return ResponseEntity.ok(ApiResponse.success(null, "Notification deleted successfully", correlationId));
    }

    @PostMapping("/device-token")
    public ResponseEntity<ApiResponse<Void>> registerDeviceToken(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false) String userIdHeader,
            @Valid @RequestBody RegisterDeviceTokenRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        String userId = resolveUserId(userIdHeader);
        notificationService.registerDeviceToken(userId, request);
        return ResponseEntity.ok(ApiResponse.success(null, "Device token registered successfully", correlationId));
    }

    private String resolveUserId(String headerUserId) {
        if (headerUserId != null && !headerUserId.isBlank()) {
            return headerUserId;
        }
        if (com.railconnect.common.context.UserContext.isAuthenticated()) {
            return com.railconnect.common.context.UserContext.getUserId();
        }
        return "guest";
    }
}
