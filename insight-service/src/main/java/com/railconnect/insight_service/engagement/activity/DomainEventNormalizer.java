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
    private static final Set<String> REVIEW_EVENT_TYPES = Set.of("ReviewSubmitted");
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
                isTrainScoped ? trainNumber : asString(payload.get("holdReference") != null ? payload.get("holdReference") : payload.get("pnr")),
                asString(raw.value().getOrDefault("source", raw.topic())),
                payload));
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
