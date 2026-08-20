package com.railconnect.insight_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.event.EventEnvelope;
import com.railconnect.common.event.insight.InsightEventPayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class InsightEventProducerTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    private InsightEventProducer producer;

    @BeforeEach
    void setUp() {
        producer = new InsightEventProducer(kafkaTemplate);
    }

    @Test
    void testPublishRecommendationGenerated() {
        InsightEventPayload payload = new InsightEventPayload(
                "ins-1", "user-1", "RECOMMENDATION", "Top Route", "Rajdhani Express", "TRAVEL", Map.of("score", 0.95), "INFO"
        );

        producer.publishRecommendationGenerated("user-1", payload);

        ArgumentCaptor<EventEnvelope> captor = ArgumentCaptor.forClass(EventEnvelope.class);
        verify(kafkaTemplate).send(eq(KafkaTopics.INSIGHT_EVENTS), eq("user-1"), captor.capture());

        EventEnvelope envelope = captor.getValue();
        assertEquals("RECOMMENDATION_GENERATED", envelope.getEventType());
        assertEquals("insight-service", envelope.getSource());
        assertNotNull(envelope.getPayload());
    }

    @Test
    void testPublishDelayAlert() {
        InsightEventPayload payload = new InsightEventPayload(
                "ins-2", null, "DELAY_ALERT", "Delay Alert", "Train 12951 delay 15m", "DELAY", Map.of("delay", 15), "WARNING"
        );

        producer.publishDelayAlert("12951", payload);

        ArgumentCaptor<EventEnvelope> captor = ArgumentCaptor.forClass(EventEnvelope.class);
        verify(kafkaTemplate).send(eq(KafkaTopics.INSIGHT_EVENTS), eq("12951"), captor.capture());

        EventEnvelope envelope = captor.getValue();
        assertEquals("DELAY_ALERT", envelope.getEventType());
        assertEquals("insight-service", envelope.getSource());
    }
}
