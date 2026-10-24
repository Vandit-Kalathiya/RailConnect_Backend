package com.railconnect.notification_service.service;

import com.railconnect.common.dto.RealtimePushMessage;
import com.railconnect.notification_service.realtime.DeliveryResult;
import com.railconnect.notification_service.realtime.RealtimeEnvelope;
import com.railconnect.notification_service.realtime.SequenceGenerator;
import com.railconnect.notification_service.realtime.WebSocketSessionRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

/**
 * Production real-time delivery over STOMP.
 *
 * <p>Design decisions that matter at scale:
 *
 * <ul>
 *   <li><b>Presence-aware send.</b> {@link WebSocketSessionRegistry#isOnline} is checked before
 *       every private send. Pushing to an offline user is pure waste — it allocates an envelope,
 *       serializes it, and hands it to a broker that has no subscriber. Skipping it turns an
 *       O(notifications) cost into an O(online users) cost, which is the difference between a
 *       system that scales and one that melts during a broadcast storm.</li>
 *
 *   <li><b>Never lose the durable copy.</b> A dropped real-time frame is acceptable because the
 *       notification is already persisted and the client reconciles its inbox on reconnect. The
 *       real-time channel is a latency optimization over the REST inbox, not the source of truth.
 *       This is what makes the whole design safe: the socket can fail without data loss.</li>
 *
 *   <li><b>Failures are contained.</b> A broker error on one frame must never abort the caller's
 *       transaction. Every send is guarded and returns a structured outcome.</li>
 *
 *   <li><b>Envelopes, not raw DTOs.</b> Each frame carries eventId/sequence/eventType so the
 *       client can dedupe and detect gaps.</li>
 * </ul>
 */
@Service
public class RealtimePushServiceImpl implements RealtimePushService {

    private static final Logger log = LoggerFactory.getLogger(RealtimePushServiceImpl.class);

    private static final String DEST_NOTIFICATIONS = "/queue/notifications";
    private static final String DEST_INSIGHTS = "/queue/insights";
    private static final String DEST_BOOKINGS = "/queue/bookings";
    private static final String DEST_PAYMENTS = "/queue/payments";
    private static final String TOPIC_INSIGHTS = "/topic/insights";
    private static final String TOPIC_TRAIN_UPDATES = "/topic/train-updates";
    private static final String TOPIC_ANNOUNCEMENTS = "/topic/announcements";
    private static final String TOPIC_ALERTS = "/topic/alerts";

    private final SimpMessagingTemplate messagingTemplate;
    private final WebSocketSessionRegistry sessionRegistry;
    private final SequenceGenerator sequenceGenerator = new SequenceGenerator();

    public RealtimePushServiceImpl(SimpMessagingTemplate messagingTemplate,
                                   WebSocketSessionRegistry sessionRegistry) {
        this.messagingTemplate = messagingTemplate;
        this.sessionRegistry = sessionRegistry;
    }

    // ───────────────────────────── Private (per-user) ─────────────────────────────

    @Override
    public DeliveryResult sendPrivateNotification(String userId, Object payload) {
        return sendPrivate(userId, DEST_NOTIFICATIONS, RealtimeEnvelope.TYPE_NOTIFICATION, payload);
    }

    @Override
    public DeliveryResult sendPrivateInsight(String userId, Object payload) {
        return sendPrivate(userId, DEST_INSIGHTS, RealtimeEnvelope.TYPE_INSIGHT, payload);
    }

    @Override
    public DeliveryResult sendPrivateBookingUpdate(String userId, Object payload) {
        return sendPrivate(userId, DEST_BOOKINGS, RealtimeEnvelope.TYPE_BOOKING, payload);
    }

    @Override
    public DeliveryResult sendPrivatePaymentUpdate(String userId, Object payload) {
        return sendPrivate(userId, DEST_PAYMENTS, RealtimeEnvelope.TYPE_PAYMENT, payload);
    }

    // ───────────────────────────── Broadcast ─────────────────────────────

    @Override
    public DeliveryResult broadcastInsight(Object payload) {
        return broadcast(TOPIC_INSIGHTS, RealtimeEnvelope.TYPE_INSIGHT, payload);
    }

    @Override
    public DeliveryResult broadcastTrainUpdate(String trainNumber, Object payload) {
        // Global feed for dashboards that show every train.
        broadcast(TOPIC_TRAIN_UPDATES, RealtimeEnvelope.TYPE_TRAIN, payload);

        // Per-train topic so a client watching one train does not receive the whole network.
        if (trainNumber != null && !trainNumber.isBlank()) {
            return broadcast("/topic/trains/" + trainNumber, RealtimeEnvelope.TYPE_TRAIN, payload);
        }
        return DeliveryResult.delivered(activeSessions(), UUID.randomUUID().toString(),
                RealtimeEnvelope.TYPE_TRAIN, 0L, TOPIC_TRAIN_UPDATES);
    }

    @Override
    public DeliveryResult broadcastAnnouncement(RealtimePushMessage message) {
        return broadcast(TOPIC_ANNOUNCEMENTS, RealtimeEnvelope.TYPE_ANNOUNCEMENT, message);
    }

    @Override
    public DeliveryResult broadcastAlert(RealtimePushMessage message) {
        return broadcast(TOPIC_ALERTS, RealtimeEnvelope.TYPE_ALERT, message);
    }

    // ───────────────────────────── Presence ─────────────────────────────

    @Override
    public boolean isUserOnline(String userId) {
        return sessionRegistry.isOnline(userId);
    }

    @Override
    public int sessionCount(String userId) {
        return sessionRegistry.sessionCount(userId);
    }

    // ───────────────────────────── Internals ─────────────────────────────

    /**
     * Sends one envelope to a single user's private queue.
     *
     * <p>The sequence is allocated before the presence check so the cursor advances even for
     * dropped frames. That is deliberate: it lets the client detect "frames exist that I never
     * received" and reconcile, rather than silently believing it is up to date.
     */
    private DeliveryResult sendPrivate(String userId, String destination, String eventType, Object payload) {
        if (userId == null || userId.isBlank()) {
            log.warn(">> [WS PUSH] Skipped {} — no userId supplied", eventType);
            return DeliveryResult.dropped("MISSING_USER_ID", null, eventType, 0L, destination);
        }

        String eventId = UUID.randomUUID().toString();
        long sequence = sequenceGenerator.next(userId);

        if (!sessionRegistry.isOnline(userId)) {
            log.debug(">> [WS PUSH] User '{}' offline — {} (seq={}) retained in inbox only",
                    userId, eventType, sequence);
            return DeliveryResult.dropped("USER_OFFLINE", eventId, eventType, sequence, destination);
        }

        int sessions = sessionRegistry.sessionCount(userId);
        RealtimeEnvelope envelope = RealtimeEnvelope.of(eventId, eventType, sequence, userId, payload);

        try {
            messagingTemplate.convertAndSendToUser(userId, destination, envelope);
            log.info(">> [WS PUSH] Delivered {} to user '{}' across {} session(s) [seq={}]",
                    eventType, userId, sessions, sequence);
            return DeliveryResult.delivered(sessions, eventId, eventType, sequence, destination);
        } catch (Exception ex) {
            // A broker failure must not propagate into the caller's transaction. The notification
            // is already persisted, so the client recovers it from the inbox on next sync.
            log.error(">> [WS PUSH ERROR] Failed to deliver {} to user '{}': {}",
                    eventType, userId, ex.getMessage());
            return DeliveryResult.dropped("BROKER_ERROR", eventId, eventType, sequence, destination);
        }
    }

    private DeliveryResult broadcast(String destination, String eventType, Object payload) {
        String eventId = UUID.randomUUID().toString();
        long sequence = sequenceGenerator.next(destination);
        int sessions = activeSessions();

        RealtimeEnvelope envelope = RealtimeEnvelope.of(eventId, eventType, sequence, null, payload);
        try {
            messagingTemplate.convertAndSend(destination, envelope);
            log.info(">> [WS PUSH] Broadcast {} to '{}' [{} active session(s), seq={}]",
                    eventType, destination, sessions, sequence);
            return DeliveryResult.delivered(sessions, eventId, eventType, sequence, destination);
        } catch (Exception ex) {
            log.error(">> [WS PUSH ERROR] Broadcast {} to '{}' failed: {}", eventType, destination, ex.getMessage());
            return DeliveryResult.dropped("BROKER_ERROR", eventId, eventType, sequence, destination);
        }
    }

    private int activeSessions() {
        return sessionRegistry.activeSessionCount();
    }

    /**
     * Exposes the per-user cursor for diagnostics and for the client's gap-detection handshake.
     *
     * @param userId the user whose cursor is requested
     * @return the highest sequence issued to that user
     */
    public long currentSequence(String userId) {
        return sequenceGenerator.current(userId);
    }

    /** @return number of frames a client is behind, given the cursor it last processed. */
    public long missedSince(String userId, long clientSequence) {
        return sequenceGenerator.missedSince(userId, clientSequence);
    }

    /** Registry snapshot for actuator/metrics. */
    public Map<String, Object> presenceSnapshot() {
        return sessionRegistry.snapshot();
    }
}
