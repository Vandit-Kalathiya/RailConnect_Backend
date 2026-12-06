package com.railconnect.insight_service.engagement.activity;

import com.railconnect.common.constant.KafkaTopics;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the event contract between feedback-service and insight-service.
 * <p>
 * The regression these tests exist for: feedback-service publishes {@code FeedbackSubmitted} on
 * {@code feedback.events}, but insight-service listened on {@code review.events} and recognised only
 * {@code ReviewSubmitted}. Review activity was therefore never consumed at all — the mismatch was
 * invisible because nothing failed; the events simply never arrived.
 */
class FeedbackTopicContractTest {

    private final DomainEventNormalizer normalizer =
            new DomainEventNormalizer(Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC));

    private RawDomainEvent envelope(String topic, String eventType) {
        Map<String, Object> value = Map.of(
                "eventId", "evt-1",
                "eventType", eventType,
                "correlationId", "corr-1",
                "occurredAt", "2026-12-06T09:59:00Z",
                "aggregateId", "review-1",
                "payload", Map.of("reviewId", "review-1", "rating", 5));
        return new RawDomainEvent(topic, "review-1", value);
    }

    @Test
    void feedbackSubmittedOnFeedbackTopicIsNormalized() {
        Optional<ActivityEvent> event = normalizer.normalize(
                envelope(KafkaTopics.FEEDBACK_EVENTS, "FeedbackSubmitted"));

        assertTrue(event.isPresent(),
                "feedback.events/FeedbackSubmitted is what feedback-service actually publishes");
        assertEquals("FeedbackSubmitted", event.get().eventType());
        assertEquals("Review", event.get().entityType());
        assertEquals("review-1", event.get().entityId());
    }

    @Test
    void feedbackModeratedOnFeedbackTopicIsNormalized() {
        Optional<ActivityEvent> event = normalizer.normalize(
                envelope(KafkaTopics.FEEDBACK_EVENTS, "FeedbackModerated"));

        assertTrue(event.isPresent());
        assertEquals("Review", event.get().entityType());
    }

    @Test
    void legacyReviewSubmittedStillWorks() {
        // Retained for producers/fixtures that still use the older name.
        Optional<ActivityEvent> event = normalizer.normalize(
                envelope(KafkaTopics.REVIEW_EVENTS, "ReviewSubmitted"));

        assertTrue(event.isPresent());
        assertEquals("Review", event.get().entityType());
    }

    @Test
    void bothReviewTopicsAreRegistered() {
        assertTrue(normalizer.normalize(envelope(KafkaTopics.REVIEW_EVENTS, "ReviewSubmitted")).isPresent());
        assertTrue(normalizer.normalize(envelope(KafkaTopics.FEEDBACK_EVENTS, "FeedbackSubmitted")).isPresent());
    }

    @Test
    void unrelatedEventTypesOnTheFeedbackTopicAreIgnored() {
        Optional<ActivityEvent> event = normalizer.normalize(
                envelope(KafkaTopics.FEEDBACK_EVENTS, "SomethingElseEntirely"));

        assertFalse(event.isPresent(), "only known review/feedback types should project");
    }

    @Test
    void unknownTopicIsIgnoredRatherThanFailing() {
        Optional<ActivityEvent> event = normalizer.normalize(envelope("some.unknown.topic", "FeedbackSubmitted"));

        assertFalse(event.isPresent());
    }
}
