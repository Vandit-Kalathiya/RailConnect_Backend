package com.railconnect.insight_service.engagement.activity;

import com.railconnect.common.constant.KafkaTopics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Maps every existing platform event shape into the canonical {@link ActivityEvent} (04),
 * dispatching per source topic rather than one large if/else chain (66). Two shapes exist
 * today:
 * <ul>
 *     <li>{@code railconnect-common}'s {@code EventEnvelope} - {@code booking.events},
 *     {@code payment.events}, {@code inventory.events}, {@code review.events}</li>
 *     <li>Raw, non-enveloped simulation-platform records - the actual topics in this codebase
 *     are {@code simulation.delay.event}/{@code simulation.train.state} (the documented HLD's
 *     illustrative name {@code train.delay.events} does not exist as a real topic here; the
 *     real topics carrying the same semantic signal - {@code TrainDelayed}, per 04's event
 *     taxonomy - are used instead, per "follow the existing codebase" where the two diverge only
 *     in naming, not in the event this engine needs)</li>
 * </ul>
 */
@Component
public class DomainEventNormalizer implements ActivityNormalizer {

    private static final Logger log = LoggerFactory.getLogger(DomainEventNormalizer.class);

    private static final Set<String> BOOKING_EVENT_TYPES = Set.of(
            "BookingCreated", "BookingConfirmed", "BookingCancelled", "BookingFailed", "BookingCompleted");

    /**
     * Review/feedback event types. feedback-service emits {@code FeedbackSubmitted} and
     * {@code FeedbackModerated} on {@code feedback.events}; {@code ReviewSubmitted} is retained
     * because the simulation and test fixtures still use it. Accepting both keeps the contract
     * tolerant of either producer without silently dropping one of them.
     */
    private static final Set<String> REVIEW_EVENT_TYPES = Set.of(
            "ReviewSubmitted", "FeedbackSubmitted", "FeedbackModerated");

    private static final Set<String> INVENTORY_EVENT_TYPES = Set.of(
            "SeatHeld", "SeatReleased", "SeatConfirmed", "RACPromoted", "WaitlistPromoted");

    private final Clock clock;
    private final Map<String, Function<RawDomainEvent, Optional<ActivityEvent>>> normalizersByTopic;

    public DomainEventNormalizer(Clock clock) {
        this.clock = clock;
        this.normalizersByTopic = Map.of(
                KafkaTopics.BOOKING_EVENTS, this::normalizeEnvelope,
                KafkaTopics.PAYMENT_EVENTS, this::normalizeEnvelope,
                KafkaTopics.INVENTORY_EVENTS, this::normalizeEnvelope,
                KafkaTopics.REVIEW_EVENTS, this::normalizeEnvelope,
                // feedback-service publishes to FEEDBACK_EVENTS, not REVIEW_EVENTS. Both are mapped
                // so review activity is actually consumed rather than silently discarded.
                KafkaTopics.FEEDBACK_EVENTS, this::normalizeEnvelope,
                "simulation.delay.event", this::normalizeSimulationDelay,
                "simulation.train.state", this::normalizeSimulationTrainState);
    }

    @Override
    public Optional<ActivityEvent> normalize(RawDomainEvent raw) {
        Function<RawDomainEvent, Optional<ActivityEvent>> normalizer = normalizersByTopic.get(raw.topic());
        if (normalizer == null) {
            log.debug("No normalizer registered for topic '{}' - ignoring.", raw.topic());
            return Optional.empty();
        }
        try {
            return normalizer.apply(raw);
        } catch (Exception ex) {
            log.warn("Failed to normalize event from topic '{}': {}", raw.topic(), ex.getMessage());
            return Optional.empty();
        }
    }

    private Optional<ActivityEvent> normalizeEnvelope(RawDomainEvent raw) {
        if (!raw.isEnvelope()) {
            return Optional.empty();
        }

        // Refuse an envelope this consumer cannot interpret rather than reading it as the current
        // format: a newer producer may have changed field meaning, and a silently wrong projection
        // is worse than an explicitly skipped event.
        String declaredVersion = asString(raw.value().get("eventVersion"));
        if (!EnvelopeSchemaVersion.isSupported(declaredVersion)) {
            return Optional.empty();
        }

        String eventType = raw.envelopeEventType();
        Map<String, Object> payload = raw.envelopePayload();

        boolean relevant = BOOKING_EVENT_TYPES.contains(eventType) || REVIEW_EVENT_TYPES.contains(eventType)
                || INVENTORY_EVENT_TYPES.contains(eventType) || raw.topic().equals(KafkaTopics.PAYMENT_EVENTS);
        if (!relevant) {
            return Optional.empty();
        }

        String userId = asString(payload.get("userId"));
        String trainNumber = asString(payload.get("trainNumber"));
        boolean isTrainScoped = trainNumber != null
                && (BOOKING_EVENT_TYPES.contains(eventType) || INVENTORY_EVENT_TYPES.contains(eventType));

        return Optional.of(new ActivityEvent(
                asString(raw.value().get("eventId")),
                eventType,
                asString(raw.value().getOrDefault("eventVersion", "1.0")),
                parseInstant(raw.value().get("occurredAt")),
                asString(raw.value().get("correlationId")),
                userId,
                null,
                isTrainScoped ? "Train" : entityTypeFor(eventType),
                isTrainScoped ? trainNumber : entityIdFor(eventType, payload),
                asString(raw.value().getOrDefault("source", raw.topic())),
                payload));
    }

    /**
     * Resolves the aggregate identifier for an enveloped event from its payload.
     * <p>
     * Each source service names its aggregate differently, so the key is chosen per event type
     * rather than by a generic guess. {@code reviewId} is included because feedback-service sends it
     * for review events; without it a review projected with a null entity id and could not be
     * correlated back to the review.
     */
    private static String entityIdFor(String eventType, Map<String, Object> payload) {
        if (REVIEW_EVENT_TYPES.contains(eventType)) {
            String reviewId = asString(payload.get("reviewId"));
            if (reviewId != null) {
                return reviewId;
            }
        }
        Object holdReference = payload.get("holdReference");
        if (holdReference != null) {
            return asString(holdReference);
        }
        Object pnr = payload.get("pnr");
        if (pnr != null) {
            return asString(pnr);
        }
        Object bookingId = payload.get("bookingId");
        if (bookingId != null) {
            return asString(bookingId);
        }
        return asString(payload.get("aggregateId"));
    }

    private Optional<ActivityEvent> normalizeSimulationDelay(RawDomainEvent raw) {
        Integer delayMinutes = asInt(raw.value().get("delayMinutes"));
        String trainNumber = asString(raw.value().get("trainNumber"));
        if (delayMinutes == null || trainNumber == null) {
            return Optional.empty();
        }
        String delayId = asString(raw.value().get("delayId"));
        return Optional.of(new ActivityEvent(
                delayId != null ? delayId : UUID.randomUUID().toString(),
                "TrainDelayed",
                "1.0",
                clock.instant(),
                asString(raw.value().get("correlationId")),
                null, // delay events are not user-scoped - fan-out handled by the trigger engine via the reverse index
                null,
                "Train",
                trainNumber,
                "simulation-service",
                raw.value()));
    }

    private Optional<ActivityEvent> normalizeSimulationTrainState(RawDomainEvent raw) {
        Integer delayMinutes = asInt(raw.value().get("delayMinutes"));
        String trainNumber = asString(raw.value().get("trainNumber"));
        if (delayMinutes == null || delayMinutes <= 0 || trainNumber == null) {
            return Optional.empty();
        }
        return Optional.of(new ActivityEvent(
                UUID.randomUUID().toString(),
                "TrainDelayed",
                "1.0",
                clock.instant(),
                null,
                null,
                null,
                "Train",
                trainNumber,
                "simulation-service",
                raw.value()));
    }

    private static String entityTypeFor(String eventType) {
        if (BOOKING_EVENT_TYPES.contains(eventType)) {
            return "Booking";
        }
        if (INVENTORY_EVENT_TYPES.contains(eventType)) {
            return "SeatHold";
        }
        if (REVIEW_EVENT_TYPES.contains(eventType)) {
            return "Review";
        }
        return "Unknown";
    }

    private static String asString(Object value) {
        return value != null ? String.valueOf(value) : null;
    }

    private static Integer asInt(Object value) {
        return value instanceof Number number ? number.intValue() : null;
    }

    private Instant parseInstant(Object value) {
        if (value == null) {
            return clock.instant();
        }
        try {
            return Instant.parse(String.valueOf(value));
        } catch (Exception ex) {
            return clock.instant();
        }
    }
}
