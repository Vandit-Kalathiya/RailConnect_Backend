package com.railconnect.notification_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.event.EventEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class NotificationEventProducer implements NotificationEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventProducer.class);
    private static final String SOURCE = "notification-service";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public NotificationEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publishNotificationSent(String notificationId, Object payload) {
        publish("NotificationSent", notificationId, payload);
    }

    @Override
    public void publishNotificationFailed(String notificationId, Object payload) {
        publish("NotificationFailed", notificationId, payload);
    }

    private void publish(String eventType, String aggregateId, Object payload) {
        String correlationId = CorrelationContext.getCorrelationId();
        EventEnvelope<Object> envelope = EventEnvelope.of(eventType, SOURCE, correlationId, payload);

        try {
            if (kafkaTemplate != null) {
                kafkaTemplate.send(KafkaTopics.NOTIFICATION_EVENTS, aggregateId, envelope);
                log.info("Published event {} for notificationId={} [correlationId={}]", eventType, aggregateId, correlationId);
            }
        } catch (Exception ex) {
            log.error("Failed to publish event {} for notificationId={}", eventType, aggregateId, ex);
        }
    }
}
