package com.railconnect.insight_service.event;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.event.EventEnvelope;
import com.railconnect.common.event.insight.InsightEventPayload;
import com.railconnect.insight_service.event.outbox.OutboxEventEntity;
import com.railconnect.insight_service.event.outbox.OutboxEventRepository;
import com.railconnect.insight_service.event.outbox.OutboxStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Verifies that insight events are written to the transactional outbox rather than sent directly.
 * <p>
 * The regression these tests exist for: the producer published fire-and-forget and swallowed
 * failures, so an event was lost whenever the broker was unavailable. The assertions about event
 * type, source, topic and aggregate key are unchanged from the previous direct-send tests — only
 * the destination moved.
 */
@ExtendWith(MockitoExtension.class)
class InsightEventProducerTest {

    @Mock
    private OutboxEventRepository outboxRepository;

    private InsightEventProducer producer;

    @BeforeEach
    void setUp() {
        producer = new InsightEventProducer(outboxRepository, testMapper());
    }

    /** Mirrors the production ObjectMapper bean in InsightConfig (JavaTimeModule is required for Instant). */
    private static ObjectMapper testMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return mapper;
    }

    private OutboxEventEntity captureRow() {
        ArgumentCaptor<OutboxEventEntity> captor = ArgumentCaptor.forClass(OutboxEventEntity.class);
        verify(outboxRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void publishRecommendationGeneratedWritesAnOutboxRow() {
        InsightEventPayload payload = new InsightEventPayload(
                "ins-1", "user-1", "RECOMMENDATION", "Top Route", "Rajdhani Express", "TRAVEL",
                Map.of("score", 0.95), "INFO");

        producer.publishRecommendationGenerated("user-1", payload);

        OutboxEventEntity row = captureRow();
        assertEquals("RECOMMENDATION_GENERATED", row.getEventType());
        assertEquals(KafkaTopics.INSIGHT_EVENTS, row.getTopic());
        assertEquals("user-1", row.getAggregateId());
        assertEquals(OutboxStatus.PENDING, row.getStatus(), "a new row must start pending");
        assertNotNull(row.getId());
    }

    @Test
    void publishDelayAlertWritesAnOutboxRow() {
        InsightEventPayload payload = new InsightEventPayload(
                "ins-2", null, "DELAY_ALERT", "Delay Alert", "Train 12951 delay 15m", "DELAY",
                Map.of("delay", 15), "WARNING");

        producer.publishDelayAlert("12951", payload);

        OutboxEventEntity row = captureRow();
        assertEquals("DELAY_ALERT", row.getEventType());
        assertEquals("12951", row.getAggregateId());
    }

    @Test
    void storedPayloadIsTheOriginalEnvelopeShape() throws Exception {
        InsightEventPayload payload = new InsightEventPayload(
                "ins-3", "user-1", "RECOMMENDATION", "Top Route", "Rajdhani Express", "TRAVEL",
                Map.of("score", 0.95), "INFO");

        producer.publishRecommendationGenerated("user-1", payload);

        OutboxEventEntity row = captureRow();
        EventEnvelope<?> envelope = testMapper().readValue(row.getPayload(), EventEnvelope.class);

        // Consumers must receive the same envelope shape as before the outbox existed.
        assertEquals("RECOMMENDATION_GENERATED", envelope.getEventType());
        assertEquals("insight-service", envelope.getSource());
        assertNotNull(envelope.getEventId());
        assertNotNull(envelope.getPayload());
    }

    @Test
    void nullAggregateIdFallsBackToAPlaceholderKey() {
        InsightEventPayload payload = new InsightEventPayload(
                "ins-4", null, "DELAY_ALERT", "Delay Alert", "msg", "DELAY", Map.of(), "WARNING");

        producer.publishDelayAlert(null, payload);

        assertEquals("SYSTEM", captureRow().getAggregateId(),
                "a null aggregate must not produce a null Kafka key");
    }

    @Test
    void publishSurgePriceAlertAndTransitInsightAlsoEnqueue() {
        InsightEventPayload payload = new InsightEventPayload(
                "ins-5", null, "SURGE", "Surge", "msg", "PRICING", Map.of(), "INFO");

        producer.publishSurgePriceAlert("12951", payload);
        producer.publishTransitInsight("agg-9", payload);

        ArgumentCaptor<OutboxEventEntity> captor = ArgumentCaptor.forClass(OutboxEventEntity.class);
        verify(outboxRepository, org.mockito.Mockito.times(2)).save(captor.capture());
        assertEquals("SURGE_PRICE_ALERT", captor.getAllValues().get(0).getEventType());
        assertEquals("TRANSIT_INSIGHT", captor.getAllValues().get(1).getEventType());
        assertEquals("agg-9", captor.getAllValues().get(1).getAggregateId());
    }

    @Test
    void unsupportedPayloadFailsLoudlyRatherThanBeingSwallowed() {
        // A payload Jackson cannot serialise is a programming error, not a transient condition.
        // The old implementation caught and logged this, which is how events went missing silently.
        InsightEventPayload unserialisable = new InsightEventPayload(
                "ins-6", "user-1", "RECOMMENDATION", "t", "b", "TRAVEL",
                Map.of("bad", new Object() {
                    @SuppressWarnings("unused")
                    public Object getSelf() {
                        return this;
                    }
                }), "INFO");

        assertThrows(RuntimeException.class, () -> producer.publishRecommendationGenerated("user-1", unserialisable));
        verify(outboxRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }
}
