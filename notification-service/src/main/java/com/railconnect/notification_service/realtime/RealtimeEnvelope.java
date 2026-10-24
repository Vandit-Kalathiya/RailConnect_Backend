package com.railconnect.notification_service.realtime;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/**
 * Canonical envelope for every real-time frame pushed to a client.
 *
 * <p>A bare DTO payload is not enough for a production real-time channel. The client needs:
 * <ul>
 *   <li>{@code eventId} — a stable identity so a redelivered frame is not shown twice;</li>
 *   <li>{@code sequence} — a monotonic per-user cursor so the client can detect that it
 *       missed frames while disconnected and reconcile from the REST inbox;</li>
 *   <li>{@code eventType} — a discriminator for client-side routing/toast selection;</li>
 *   <li>{@code occurredAt} — server-authoritative time, independent of client clock skew.</li>
 * </ul>
 *
 * <p>{@code @JsonInclude(NON_NULL)} keeps frames compact: at millions of notifications the
 * difference between omitting and emitting null fields is real bandwidth on the wire.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RealtimeEnvelope(
        String eventId,
        String eventType,
        long sequence,
        String userId,
        Instant occurredAt,
        Object payload,
        Map<String, Object> metadata
) {
    public static final String TYPE_NOTIFICATION = "NOTIFICATION";
    public static final String TYPE_INSIGHT = "INSIGHT";
    public static final String TYPE_BOOKING = "BOOKING_UPDATE";
    public static final String TYPE_PAYMENT = "PAYMENT_UPDATE";
    public static final String TYPE_TRAIN = "TRAIN_UPDATE";
    public static final String TYPE_ANNOUNCEMENT = "ANNOUNCEMENT";
    public static final String TYPE_ALERT = "SYSTEM_ALERT";
    public static final String TYPE_SESSION = "SESSION";

    public static RealtimeEnvelope of(String eventId, String eventType, long sequence,
                                      String userId, Object payload) {
        return new RealtimeEnvelope(eventId, eventType, sequence, userId, Instant.now(), payload, null);
    }
}
