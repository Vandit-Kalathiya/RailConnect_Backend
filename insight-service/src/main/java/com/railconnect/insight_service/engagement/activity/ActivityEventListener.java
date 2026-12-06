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
            KafkaTopics.BOOKING_EVENTS, KafkaTopics.PAYMENT_EVENTS, KafkaTopics.INVENTORY_EVENTS,
            KafkaTopics.REVIEW_EVENTS, KafkaTopics.FEEDBACK_EVENTS,
            "simulation.delay.event", "simulation.train.state"
    })
    public void onDomainEvent(ConsumerRecord<String, Map<String, Object>> record) {
        RawDomainEvent raw = new RawDomainEvent(record.topic(), record.key(), record.value());
        metrics.recordEventConsumed(record.topic());

        String idempotencyKey = idempotencyKeyFor(raw, record);
        if (!idempotencyGuard.isAlreadyProcessed(idempotencyKey)) {
            processEvent(record, raw);
        } else {
            log.debug("Skipping already-processed event '{}' on topic '{}' (35)", idempotencyKey, record.topic());
        }
    }

    /**
     * Processes one record and only then records it as handled.
     * <p>
     * The ordering matters: marking the key <em>before</em> processing meant a failure left the
     * event permanently marked as done, so the retry was skipped and the event was lost silently.
     * Here a failure propagates, the key is not recorded, and the container's error handler retries
     * the record and eventually routes it to the DLQ.
     */
    private void processEvent(ConsumerRecord<String, Map<String, Object>> record, RawDomainEvent raw) {
        Optional<ActivityEvent> normalized = normalizer.normalize(raw);
        if (normalized.isEmpty()) {
            // Nothing to project: record it so redelivery does not re-run normalization.
            idempotencyGuard.markProcessed(idempotencyKeyFor(raw, record));
            return;
        }

        ActivityEvent event = normalized.get();
        try {
            updateLegacySignals(raw, event);
            pipeline.process(event);
        } catch (Exception ex) {
            // Deliberately not swallowed. Swallowing returned normally, so Kafka committed the
            // offset and the event was lost with only a log line. Rethrowing lets the configured
            // error handler retry and then dead-letter a genuinely poisonous record.
            metrics.recordIngestionFailure(record.topic());
            log.error("Failed to process domain event from topic '{}'; will be retried/DLQ'd: {}",
                    record.topic(), ex.getMessage(), ex);
            throw ex;
        }

        idempotencyGuard.markProcessed(idempotencyKeyFor(raw, record));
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
