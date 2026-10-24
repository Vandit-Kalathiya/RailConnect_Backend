package com.railconnect.notification_service.realtime;

import java.time.Instant;

/**
 * Outcome of a single real-time delivery attempt.
 *
 * @param delivered   true when the frame was handed to at least one live session
 * @param onlineUsers number of live sessions the frame was addressed to (0 == user offline)
 * @param eventId     identity of the frame that was (or would have been) sent
 * @param eventType   discriminator of the frame
 * @param sequence    per-user cursor value assigned to this frame
 * @param destination the STOMP destination used
 * @param reason      why delivery did not occur, when {@code delivered} is false
 * @param at          server timestamp of the attempt
 */
public record DeliveryResult(
        boolean delivered,
        int onlineUsers,
        String eventId,
        String eventType,
        long sequence,
        String destination,
        String reason,
        Instant at
) {
    public static DeliveryResult delivered(int sessions, String eventId, String eventType,
                                           long sequence, String destination) {
        return new DeliveryResult(true, sessions, eventId, eventType, sequence, destination, null, Instant.now());
    }

    public static DeliveryResult dropped(String reason, String eventId, String eventType,
                                         long sequence, String destination) {
        return new DeliveryResult(false, 0, eventId, eventType, sequence, destination, reason, Instant.now());
    }

    /** @return true when the user was offline and the frame was therefore not sent. */
    public boolean wasOffline() {
        return !delivered && "USER_OFFLINE".equals(reason);
    }
}
