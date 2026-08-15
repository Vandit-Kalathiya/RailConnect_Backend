package com.railconnect.notification_service.service;

import com.railconnect.notification_service.dto.NotificationDto;
import com.railconnect.notification_service.dto.RegisterDeviceTokenRequest;
import com.railconnect.notification_service.dto.SendNotificationRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface NotificationService {
    NotificationDto sendNotification(SendNotificationRequest request);
    Page<NotificationDto> getUserInbox(String userId, Pageable pageable);
    void markAsRead(String notificationId);
    void registerDeviceToken(String userId, RegisterDeviceTokenRequest request);
}
