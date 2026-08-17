package com.railconnect.user_service.auth.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.event.EventEnvelope;
import com.railconnect.common.event.auth.AuthEventPayload;
import com.railconnect.common.event.auth.AuthEventType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class AuthEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(AuthEventPublisher.class);
    private static final String SOURCE = "user-service";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public AuthEventPublisher(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public void publishEvent(AuthEventType eventType, String userId, String email,
                             String phoneNumber, String ipAddress, String userAgent,
                             Map<String, Object> metadata) {
        AuthEventPayload payload = AuthEventPayload.builder()
                .eventType(eventType)
                .userId(userId)
                .email(email)
                .phoneNumber(phoneNumber)
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .metadata(metadata)
                .build();

        String correlationId = CorrelationContext.getCorrelationId();
        EventEnvelope<AuthEventPayload> envelope = EventEnvelope.of(
                eventType.name(),
                SOURCE,
                correlationId,
                payload
        );

        try {
            if (kafkaTemplate != null) {
                String aggregateId = userId != null ? userId : (email != null ? email : (phoneNumber != null ? phoneNumber : "anonymous"));
                kafkaTemplate.send(KafkaTopics.AUTH_EVENTS, aggregateId, envelope);
                log.info("Published auth event {} for key={} [correlationId={}]", eventType, aggregateId, correlationId);
            }
        } catch (Exception ex) {
            log.error("Failed to publish auth event {} for userId={}", eventType, userId, ex);
        }
    }
}
