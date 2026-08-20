package com.railconnect.insight_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.event.EventEnvelope;
import com.railconnect.common.event.insight.InsightEventPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class InsightEventProducer implements InsightEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(InsightEventProducer.class);
    private static final String SOURCE = "insight-service";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public InsightEventProducer(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publishRecommendationGenerated(String userId, InsightEventPayload payload) {
        publish("RECOMMENDATION_GENERATED", userId != null ? userId : "SYSTEM", payload);
    }

    @Override
    public void publishDelayAlert(String trainNumber, InsightEventPayload payload) {
        publish("DELAY_ALERT", trainNumber != null ? trainNumber : "SYSTEM", payload);
    }

    @Override
    public void publishSurgePriceAlert(String trainNumber, InsightEventPayload payload) {
        publish("SURGE_PRICE_ALERT", trainNumber != null ? trainNumber : "SYSTEM", payload);
    }

    @Override
    public void publishTransitInsight(String aggregateId, InsightEventPayload payload) {
        publish("TRANSIT_INSIGHT", aggregateId != null ? aggregateId : "BROADCAST", payload);
    }

    private void publish(String eventType, String aggregateId, InsightEventPayload payload) {
        String correlationId = CorrelationContext.getCorrelationId();
        EventEnvelope<InsightEventPayload> envelope = EventEnvelope.of(eventType, SOURCE, correlationId, payload);

        try {
            if (kafkaTemplate != null) {
                kafkaTemplate.send(KafkaTopics.INSIGHT_EVENTS, aggregateId, envelope);
                log.info(">> [KAFKA PUBLISH] Published event '{}' to '{}' for aggregateId='{}' [correlationId='{}']",
                        eventType, KafkaTopics.INSIGHT_EVENTS, aggregateId, correlationId);
            }
        } catch (Exception ex) {
            log.error(">> [KAFKA PUBLISH ERROR] Failed to publish event '{}' for aggregateId='{}'", eventType, aggregateId, ex);
        }
    }
}
