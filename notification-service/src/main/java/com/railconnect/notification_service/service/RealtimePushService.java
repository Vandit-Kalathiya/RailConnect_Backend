package com.railconnect.notification_service.service;

import com.railconnect.common.dto.RealtimePushMessage;

public interface RealtimePushService {

    void sendPrivateNotification(String userId, Object payload);

    void sendPrivateInsight(String userId, Object payload);

    void sendPrivateBookingUpdate(String userId, Object payload);

    void sendPrivatePaymentUpdate(String userId, Object payload);

    void broadcastInsight(Object payload);

    void broadcastTrainUpdate(String trainNumber, Object payload);

    void broadcastAnnouncement(RealtimePushMessage message);

    void broadcastAlert(RealtimePushMessage message);
}
