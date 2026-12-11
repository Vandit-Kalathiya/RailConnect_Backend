package com.railconnect.notification_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.event.EventEnvelope;
import com.railconnect.notification_service.repository.DeviceTokenRepository;
import com.railconnect.notification_service.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Consumes {@code UserDeleted} events from {@code user.events} to purge
 * user notifications and device tokens in bulk.
 */
@Component
public class UserEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(UserEventConsumer.class);

    private final NotificationRepository notificationRepository;
    private final DeviceTokenRepository deviceTokenRepository;

    public UserEventConsumer(NotificationRepository notificationRepository,
                             DeviceTokenRepository deviceTokenRepository) {
        this.notificationRepository = notificationRepository;
        this.deviceTokenRepository = deviceTokenRepository;
    }

    @KafkaListener(topics = KafkaTopics.USER_EVENTS, groupId = "notification-user-group")
    @Transactional
    public void onUserEvent(EventEnvelope<?> envelope) {
        if (envelope == null || !"UserDeleted".equalsIgnoreCase(envelope.getEventType())) {
            return;
        }
        Object rawPayload = envelope.getPayload();
        if (!(rawPayload instanceof Map<?, ?> payload)) {
            return;
        }
        Object rawUserId = payload.get("userId");
        String userId = rawUserId != null ? rawUserId.toString() : null;
        if (userId == null || userId.isBlank()) {
            return;
        }

        int deletedNotifications = notificationRepository.deleteAllByUserId(userId);
        int deletedTokens = deviceTokenRepository.deleteAllByUserId(userId);
        log.info("Cleaned up user data in notification-service for userId={}: notifications={}, deviceTokens={}",
                userId, deletedNotifications, deletedTokens);
    }
}
