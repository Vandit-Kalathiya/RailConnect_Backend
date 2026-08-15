package com.railconnect.feedback_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.event.EventEnvelope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class FeedbackEventProducer implements FeedbackEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(FeedbackEventProducer.class);
    private static final String SOURCE = "feedback-service";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public FeedbackEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publishFeedbackSubmitted(String reviewId, Object payload) {
        publish("FeedbackSubmitted", reviewId, payload);
    }

    @Override
    public void publishFeedbackModerated(String reviewId, Object payload) {
        publish("FeedbackModerated", reviewId, payload);
    }

    private void publish(String eventType, String aggregateId, Object payload) {
        String correlationId = CorrelationContext.getCorrelationId();
        EventEnvelope<Object> envelope = EventEnvelope.of(eventType, SOURCE, correlationId, payload);

        try {
            if (kafkaTemplate != null) {
                kafkaTemplate.send(KafkaTopics.FEEDBACK_EVENTS, aggregateId, envelope);
                log.info("Published event {} for reviewId={} [correlationId={}]", eventType, aggregateId, correlationId);
            }
        } catch (Exception ex) {
            log.error("Failed to publish event {} for reviewId={}", eventType, aggregateId, ex);
        }
    }
}
