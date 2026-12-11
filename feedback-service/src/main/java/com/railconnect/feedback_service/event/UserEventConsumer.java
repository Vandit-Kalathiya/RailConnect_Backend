package com.railconnect.feedback_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.event.EventEnvelope;
import com.railconnect.feedback_service.repository.ReviewRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Consumes {@code UserDeleted} events from {@code user.events} to delete
 * reviews authored by the deleted user.
 */
@Component
public class UserEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(UserEventConsumer.class);

    private final ReviewRepository reviewRepository;

    public UserEventConsumer(ReviewRepository reviewRepository) {
        this.reviewRepository = reviewRepository;
    }

    @KafkaListener(topics = KafkaTopics.USER_EVENTS, groupId = "feedback-user-group")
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

        int deletedReviews = reviewRepository.deleteAllByUserId(userId);
        log.info("Cleaned up user data in feedback-service for userId={}: reviews={}", userId, deletedReviews);
    }
}
