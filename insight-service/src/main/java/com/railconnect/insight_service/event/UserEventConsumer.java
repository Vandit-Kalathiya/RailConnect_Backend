package com.railconnect.insight_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.event.EventEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Consumes {@code UserDeleted} events from {@code user.events} to bulk-delete
 * all user-scoped records across {@code railconnect_insights}.
 */
@Component("insightUserEventConsumer")
public class UserEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(UserEventConsumer.class);

    private static final List<String> USER_SCOPED_TABLES = List.of(
            "chat_conversations",
            "travel_recommendations",
            "proactive_insights",
            "delivery_decision",
            "notification_preferences",
            "accessibility_profiles",
            "workflow_execution",
            "recommendations",
            "trigger_firings",
            "experiment_assignments",
            "tracked_bookings",
            "journey_timeline_item",
            "disruption_case"
    );

    private final JdbcTemplate jdbcTemplate;

    public UserEventConsumer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @KafkaListener(topics = KafkaTopics.USER_EVENTS, groupId = "insight-user-group")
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

        int totalDeleted = 0;
        for (String table : USER_SCOPED_TABLES) {
            totalDeleted += jdbcTemplate.update("DELETE FROM " + table + " WHERE user_id = ?", userId);
        }
        log.info("Cleaned up user data in insight-service for userId={}: rowsDeleted={}", userId, totalDeleted);
    }
}
