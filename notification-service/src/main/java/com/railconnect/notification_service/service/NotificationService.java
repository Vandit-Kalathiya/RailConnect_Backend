package com.railconnect.notification_service.service;

import com.railconnect.notification_service.dto.NotificationDto;
import com.railconnect.notification_service.dto.RegisterDeviceTokenRequest;
import com.railconnect.notification_service.dto.SendNotificationRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;

public interface NotificationService {
    NotificationDto sendNotification(SendNotificationRequest request);
    Page<NotificationDto> getUserInbox(String userId, Pageable pageable);

    /**
     * Returns notifications created strictly after {@code since}, oldest first.
     *
     * <p>Backs the client's gap recovery: after a WebSocket reconnect the client replays the
     * frames it missed while offline instead of silently showing stale data until the user
     * happens to refresh the page. Results are ordered ascending so the client can apply them
     * in delivery order and advance its cursor correctly.
     */
    List<NotificationDto> getNotificationsSince(String userId, Instant since, int limit);

    NotificationDto markAsRead(String notificationId, String userId);
    int markAllAsRead(String userId);
    int clearReadNotifications(String userId);
    int clearAllNotifications(String userId);
    void deleteNotification(String notificationId, String userId);
    long getUnreadCount(String userId);
    void registerDeviceToken(String userId, RegisterDeviceTokenRequest request);
}
