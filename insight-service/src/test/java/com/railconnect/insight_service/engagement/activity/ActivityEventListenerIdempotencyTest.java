package com.railconnect.insight_service.engagement.activity;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.insight_service.engagement.observability.EngagementMetrics;
import com.railconnect.insight_service.event.consumer.OperationalSignalService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the two correctness properties of the activity listener:
 * <ol>
 *   <li>A failed event is <b>not</b> marked processed, so it can be retried and dead-lettered
 *       rather than silently lost.</li>
 *   <li>A successful event <b>is</b> marked processed, so redelivery does not duplicate side
 *       effects.</li>
 * </ol>
 * The regression these tests exist for: the guard marked the key <em>before</em> processing, so a
 * failure left the event permanently marked as done and the retry was skipped.
 */
@ExtendWith(MockitoExtension.class)
class ActivityEventListenerIdempotencyTest {

    @Mock
    private ActivityNormalizer normalizer;
    @Mock
    private ActivityPipeline pipeline;
    @Mock
    private ProcessedEventInbox inbox;
    @Mock
    private EngagementMetrics metrics;
    @Mock
    private OperationalSignalService operationalSignalService;
    @Mock
    private BookingJourneyTracker bookingJourneyTracker;

    private ActivityEventListener listener;

    @BeforeEach
    void setUp() {
        listener = new ActivityEventListener(normalizer, pipeline, inbox, metrics,
                operationalSignalService, bookingJourneyTracker);
        lenient().when(inbox.isAlreadyProcessed(anyString(), anyString())).thenReturn(false);
    }

    private ConsumerRecord<String, Map<String, Object>> record(String topic, String eventId) {
        Map<String, Object> value = Map.of(
                "eventId", eventId,
                "eventType", "BookingConfirmed",
                "payload", Map.of("bookingId", "b-1"));
        return new ConsumerRecord<>(topic, 0, 42L, "key-1", value);
    }

    private ActivityEvent event() {
        return new ActivityEvent("evt-x", "BookingConfirmed", "1", java.time.Instant.now(),
                "corr-1", "user-1", "session-1", "Booking", "b-1", "booking-service", Map.of());
    }

    // ------------------------------------------------------------ failure is not marked done

    @Test
    void failedProcessingIsNotMarkedProcessed() {
        when(normalizer.normalize(any())).thenReturn(Optional.of(event()));
        doThrow(new IllegalStateException("projection write failed")).when(pipeline).process(any());

        ConsumerRecord<String, Map<String, Object>> rec = record(KafkaTopics.BOOKING_EVENTS, "evt-1");

        assertThrows(IllegalStateException.class, () -> listener.onDomainEvent(rec),
                "a processing failure must propagate so the container retries or dead-letters it");

        verify(inbox, never()).markProcessed(anyString(), anyString(), any(), anyString(), any(), any());
        verify(metrics).recordIngestionFailure(KafkaTopics.BOOKING_EVENTS);
    }

    @Test
    void failurePropagatesSoTheDlqHandlerCanSeeIt() {
        when(normalizer.normalize(any())).thenReturn(Optional.of(event()));
        doThrow(new RuntimeException("poison payload")).when(pipeline).process(any());

        // Swallowing here would commit the offset and lose the event with only a log line.
        assertThrows(RuntimeException.class,
                () -> listener.onDomainEvent(record(KafkaTopics.BOOKING_EVENTS, "evt-poison")));
    }

    // ------------------------------------------------------------ success is marked done

    @Test
    void successfulProcessingIsMarkedProcessed() {
        when(normalizer.normalize(any())).thenReturn(Optional.of(event()));

        listener.onDomainEvent(record(KafkaTopics.BOOKING_EVENTS, "evt-2"));

        verify(pipeline).process(any());
        verify(inbox).markProcessed(eq("evt-2"), anyString(), any(), anyString(), any(), any());
    }

    @Test
    void alreadyProcessedEventIsSkippedWithoutProcessing() {
        when(inbox.isAlreadyProcessed(eq("evt-3"), anyString())).thenReturn(true);

        listener.onDomainEvent(record(KafkaTopics.BOOKING_EVENTS, "evt-3"));

        verify(pipeline, never()).process(any());
        verify(normalizer, never()).normalize(any());
    }

    @Test
    void unnormalizableEventIsMarkedSoRedeliveryDoesNotRerunIt() {
        when(normalizer.normalize(any())).thenReturn(Optional.empty());

        listener.onDomainEvent(record(KafkaTopics.BOOKING_EVENTS, "evt-4"));

        verify(pipeline, never()).process(any());
        verify(inbox).markProcessed(eq("evt-4"), anyString(), any(), anyString(), any(), any());
    }

    // ------------------------------------------------------------ feedback topic alignment

    @Test
    void feedbackTopicIsConsumedAndProcessed() {
        when(normalizer.normalize(any())).thenReturn(Optional.of(event()));

        listener.onDomainEvent(record(KafkaTopics.FEEDBACK_EVENTS, "evt-feedback-1"));

        // feedback-service publishes to feedback.events; before this fix the listener did not
        // subscribe to it at all, so review activity was silently never consumed.
        verify(pipeline).process(any());
        verify(inbox).markProcessed(eq("evt-feedback-1"), anyString(), any(), anyString(), any(), any());
    }

    // ------------------------------------------------------------ idempotency key derivation

    @Test
    void nonEnvelopedRecordFallsBackToTopicPartitionOffsetKey() {
        ConsumerRecord<String, Map<String, Object>> rec =
                new ConsumerRecord<>(KafkaTopics.BOOKING_EVENTS, 2, 99L, "k", Map.of("raw", "value"));
        when(normalizer.normalize(any())).thenReturn(Optional.of(event()));

        listener.onDomainEvent(rec);

        verify(inbox).markProcessed(eq(KafkaTopics.BOOKING_EVENTS + ":2:99"), anyString(), any(), anyString(), any(), any());
    }
}
