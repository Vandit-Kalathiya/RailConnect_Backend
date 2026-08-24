package com.railconnect.insight_service.engagement.trigger;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * The durable "why" behind a fired trigger (06) - always records which trigger fired and the
 * exact context that made it true, so every downstream recommendation can answer "why am I
 * seeing this" (07, 08, 11's explanation endpoint).
 */
public record TriggerMatch(
        String triggerId,
        TriggerType triggerType,
        String eventId,
        String userId,
        Instant timestamp,
        Severity severity,
        Map<String, Object> context) {

    public static TriggerMatch of(TriggerType type, Severity severity, String eventId, String userId,
                                   Instant timestamp, Map<String, Object> context) {
        return new TriggerMatch(UUID.randomUUID().toString(), type, eventId, userId, timestamp, severity, Map.copyOf(context));
    }
}
