package com.railconnect.notification_service.event;

public interface NotificationEventPublisher {
    void publishNotificationSent(String notificationId, Object payload);
    void publishNotificationFailed(String notificationId, Object payload);
}
