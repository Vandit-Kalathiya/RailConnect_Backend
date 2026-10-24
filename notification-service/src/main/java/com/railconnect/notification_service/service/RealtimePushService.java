package com.railconnect.notification_service.service;

import com.railconnect.common.dto.RealtimePushMessage;
import com.railconnect.notification_service.realtime.DeliveryResult;

/**
 * Real-time delivery contract for the STOMP/WebSocket channel.
 *
 * <p>Every method returns a {@link DeliveryResult} instead of {@code void}. Fire-and-forget
 * delivery is the single biggest reason real-time notification bugs go unnoticed: the caller
 * cannot distinguish "pushed to a live client" from "user had no session, frame dropped".
 * Returning the outcome makes that observable in logs, metrics, and tests.
 */
public interface RealtimePushService {

    DeliveryResult sendPrivateNotification(String userId, Object payload);

    DeliveryResult sendPrivateInsight(String userId, Object payload);

    DeliveryResult sendPrivateBookingUpdate(String userId, Object payload);

    DeliveryResult sendPrivatePaymentUpdate(String userId, Object payload);

    DeliveryResult broadcastInsight(Object payload);

    DeliveryResult broadcastTrainUpdate(String trainNumber, Object payload);

    DeliveryResult broadcastAnnouncement(RealtimePushMessage message);

    DeliveryResult broadcastAlert(RealtimePushMessage message);

    /**
     * @return true when the user currently has at least one live STOMP session.
     *         Callers use this to decide whether an additional channel (push/SMS) is needed.
     */
    boolean isUserOnline(String userId);

    /** @return number of live sessions for a user across all tabs/devices. */
    int sessionCount(String userId);

    /**
     * @return a point-in-time snapshot of real-time channel health (online users, active
     *         sessions, cumulative connects/disconnects) for diagnostics and metrics.
     */
    java.util.Map<String, Object> presenceSnapshot();
}
