package com.railconnect.notification_service.service;

import com.railconnect.notification_service.dto.NotificationDto;
import com.railconnect.notification_service.dto.RegisterDeviceTokenRequest;
import com.railconnect.notification_service.dto.SendNotificationRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface NotificationService {
    NotificationDto sendNotification(SendNotificationRequest request);
    Page<NotificationDto> getUserInbox(String userId, Pageable pageable);
    NotificationDto markAsRead(String notificationId, String userId);
    int markAllAsRead(String userId);
    int clearReadNotifications(String userId);
    int clearAllNotifications(String userId);
    void deleteNotification(String notificationId, String userId);
    long getUnreadCount(String userId);
    void registerDeviceToken(String userId, RegisterDeviceTokenRequest request);
}
