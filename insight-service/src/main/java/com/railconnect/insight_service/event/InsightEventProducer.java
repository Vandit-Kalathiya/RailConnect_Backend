package com.railconnect.insight_service.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.event.EventEnvelope;
import com.railconnect.common.event.insight.InsightEventPayload;
import com.railconnect.insight_service.event.outbox.OutboxEventEntity;
import com.railconnect.insight_service.event.outbox.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records insight domain events in the transactional outbox.
 * <p>
 * This deliberately does <b>not</b> publish to Kafka. The previous implementation sent directly and
 * swallowed any failure, so an event was lost whenever the broker was unavailable or the process
 * died between a business commit and the publish. Writing a durable row instead means the intent to
 * publish survives a crash, and {@link com.railconnect.insight_service.event.outbox.OutboxPublisherScheduler}
 * delivers it afterwards with retries.
 * <p>
 * Writes join the caller's transaction when one exists ({@code REQUIRED}), so the business change
 * and the outbox row commit or roll back together. When the caller has no transaction — the
 * prediction services are not transactional — the row is still committed durably on its own, which
 * is strictly better than the previous in-memory send.
 */
@Component
public class InsightEventProducer implements InsightEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(InsightEventProducer.class);
    private static final String SOURCE = "insight-service";
    private static final String AGGREGATE_TYPE = "InsightEvent";

    private final OutboxEventRepository outboxRepository;
    private final ObjectMapper objectMapper;

    public InsightEventProducer(OutboxEventRepository outboxRepository, ObjectMapper objectMapper) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void publishRecommendationGenerated(String userId, InsightEventPayload payload) {
        enqueue("RECOMMENDATION_GENERATED", userId != null ? userId : "SYSTEM", payload);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void publishDelayAlert(String trainNumber, InsightEventPayload payload) {
        enqueue("DELAY_ALERT", trainNumber != null ? trainNumber : "SYSTEM", payload);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void publishSurgePriceAlert(String trainNumber, InsightEventPayload payload) {
        enqueue("SURGE_PRICE_ALERT", trainNumber != null ? trainNumber : "SYSTEM", payload);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void publishTransitInsight(String aggregateId, InsightEventPayload payload) {
        enqueue("TRANSIT_INSIGHT", aggregateId != null ? aggregateId : "BROADCAST", payload);
    }

    /**
     * Writes one outbox row.
     * <p>
     * A serialisation failure is the only case that cannot be deferred, and it is a programming
     * error in the payload rather than a transient condition — so it propagates instead of being
     * swallowed, which is how the previous implementation hid lost events.
     */
    private void enqueue(String eventType, String aggregateId, InsightEventPayload payload) {
        String correlationId = CorrelationContext.getCorrelationId();
        EventEnvelope<InsightEventPayload> envelope =
                EventEnvelope.of(eventType, SOURCE, correlationId, payload);

        String json;
        try {
            json = objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException ex) {
            log.error("Cannot serialise outbox event '{}' for aggregateId='{}'", eventType, aggregateId, ex);
            throw new IllegalStateException(
                    "Failed to serialise insight event '" + eventType + "' for outbox", ex);
        }

        OutboxEventEntity row = new OutboxEventEntity();
        row.setAggregateType(AGGREGATE_TYPE);
        row.setAggregateId(aggregateId);
        row.setEventType(eventType);
        row.setTopic(KafkaTopics.INSIGHT_EVENTS);
        row.setPayload(json);
        row.setCorrelationId(correlationId);

        outboxRepository.save(row);
        log.debug("Enqueued outbox event '{}' (id={}) for aggregateId='{}'",
                eventType, row.getId(), aggregateId);
    }
}
