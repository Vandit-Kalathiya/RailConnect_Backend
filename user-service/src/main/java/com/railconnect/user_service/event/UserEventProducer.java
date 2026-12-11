package com.railconnect.user_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.event.EventEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class UserEventProducer implements UserEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(UserEventProducer.class);
    private static final String USER_EVENTS_TOPIC = KafkaTopics.USER_EVENTS;
    private static final String SOURCE = "user-service";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public UserEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publishUserCreated(String userId, Object payload) {
        publish("UserCreated", userId, payload);
    }

    @Override
    public void publishUserUpdated(String userId, Object payload) {
        publish("UserUpdated", userId, payload);
    }

    @Override
    public void publishPassengerAdded(String userId, Object payload) {
        publish("PassengerAdded", userId, payload);
    }

    @Override
    public void publishPreferenceUpdated(String userId, Object payload) {
        publish("PreferenceUpdated", userId, payload);
    }

    @Override
    public void publishUserDeleted(String userId, Object payload) {
        publish("UserDeleted", userId, payload);
    }

    private void publish(String eventType, String aggregateId, Object payload) {
        String correlationId = CorrelationContext.getCorrelationId();
        EventEnvelope<Object> envelope = EventEnvelope.of(eventType, SOURCE, correlationId, payload);

        try {
            if (kafkaTemplate != null) {
                kafkaTemplate.send(USER_EVENTS_TOPIC, aggregateId, envelope);
                log.info("Published event {} for userId={} [correlationId={}]", eventType, aggregateId, correlationId);
            }
        } catch (Exception ex) {
            log.error("Failed to publish event {} for userId={}", eventType, aggregateId, ex);
        }
    }
}
