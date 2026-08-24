package com.railconnect.insight_service.engagement.activity;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.insight_service.engagement.observability.EngagementMetrics;
import com.railconnect.insight_service.event.consumer.OperationalSignalService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

/**
 * The single Kafka entry point driving the whole engagement pipeline (03, 15). Every existing
 * activity-producing topic is consumed here; idempotency is checked before any processing so
 * at-least-once redelivery never produces duplicate triggers/recommendations (35).
 * <p>
 * Also keeps {@link OperationalSignalService} (the pre-existing, pull-based AI delay-prediction
 * feature's live-signal cache) up to date - consolidated into this single consumer rather than a
 * second listener on the same topics/group, which would otherwise race for partition assignment
 * with this one (see {@code ENGAGEMENT_ARCHITECTURE.md}).
 */
@Component
public class ActivityEventListener {

    private static final Logger log = LoggerFactory.getLogger(ActivityEventListener.class);

    private final ActivityNormalizer normalizer;
    private final ActivityPipeline pipeline;
    private final IdempotencyGuard idempotencyGuard;
    private final EngagementMetrics metrics;
    private final OperationalSignalService operationalSignalService;
    private final BookingJourneyTracker bookingJourneyTracker;

    public ActivityEventListener(ActivityNormalizer normalizer, ActivityPipeline pipeline, IdempotencyGuard idempotencyGuard,
                                  EngagementMetrics metrics, OperationalSignalService operationalSignalService,
                                  BookingJourneyTracker bookingJourneyTracker) {
        this.normalizer = normalizer;
        this.pipeline = pipeline;
        this.idempotencyGuard = idempotencyGuard;
        this.metrics = metrics;
        this.operationalSignalService = operationalSignalService;
        this.bookingJourneyTracker = bookingJourneyTracker;
    }

    @KafkaListener(groupId = "insight-service-group", topics = {
            KafkaTopics.BOOKING_EVENTS, KafkaTopics.PAYMENT_EVENTS, KafkaTopics.INVENTORY_EVENTS, KafkaTopics.REVIEW_EVENTS,
            "simulation.delay.event", "simulation.train.state"
    })
    public void onDomainEvent(ConsumerRecord<String, Map<String, Object>> record) {
        RawDomainEvent raw = new RawDomainEvent(record.topic(), record.key(), record.value());
        metrics.recordEventConsumed(record.topic());

        String idempotencyKey = idempotencyKeyFor(raw, record);
        if (!idempotencyGuard.markIfNotProcessed(idempotencyKey)) {
            log.debug("Skipping already-processed event '{}' on topic '{}' (35)", idempotencyKey, record.topic());
            return;
        }

        try {
            Optional<ActivityEvent> normalized = normalizer.normalize(raw);
            normalized.ifPresent(event -> {
                updateLegacySignals(raw, event);
                pipeline.process(event);
            });
        } catch (Exception ex) {
            metrics.recordIngestionFailure(record.topic());
            log.error("Failed to process domain event from topic '{}': {}", record.topic(), ex.getMessage(), ex);
        }
    }

    private void updateLegacySignals(RawDomainEvent raw, ActivityEvent event) {
        if ("TrainDelayed".equals(event.eventType())) {
            Integer delayMinutes = event.payloadInt("delayMinutes");
            if (delayMinutes != null && event.entityId() != null) {
                operationalSignalService.recordDelay(event.entityId(), delayMinutes);
            }
        }
        if (raw.isEnvelope()) {
            operationalSignalService.recordBookingActivity(event.entityId(), event.eventType());
        }

        if ("BookingConfirmed".equals(event.eventType())) {
            bookingJourneyTracker.trackBookingConfirmed(raw.envelopePayload());
        } else if ("ReviewSubmitted".equals(event.eventType())) {
            bookingJourneyTracker.markReviewed(raw.envelopePayload());
        }
    }

    private String idempotencyKeyFor(RawDomainEvent raw, ConsumerRecord<String, Map<String, Object>> record) {
        if (raw.isEnvelope() && raw.value().get("eventId") != null) {
            return String.valueOf(raw.value().get("eventId"));
        }
        return record.topic() + ":" + record.partition() + ":" + record.offset();
    }
}
