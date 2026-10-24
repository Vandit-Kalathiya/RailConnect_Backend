package com.railconnect.notification_service.realtime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;
import org.springframework.web.socket.messaging.SessionUnsubscribeEvent;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Tracks live STOMP sessions per user.
 *
 * <p>Why this exists: a push to an offline user is a silent no-op. Without a registry the
 * service cannot tell "delivered to 3 open tabs" from "the user has no client connected",
 * which makes real-time delivery impossible to verify and impossible to reason about
 * operationally. This registry answers that question in O(1) and exposes it for metrics.
 *
 * <p>Thread-safety: STOMP session events arrive on the inbound channel and disconnect events
 * on the WebSocket container thread, so all mutations go through concurrent maps. The
 * reference-counted session set means one user may have many tabs/devices connected and the
 * user is only considered offline once the last one disconnects.
 */
@Component
public class WebSocketSessionRegistry {

    private static final Logger log = LoggerFactory.getLogger(WebSocketSessionRegistry.class);

    /** userId -> set of live STOMP session ids */
    private final Map<String, Set<String>> userSessions = new ConcurrentHashMap<>();

    /** sessionId -> userId, for O(1) cleanup on disconnect */
    private final Map<String, String> sessionOwners = new ConcurrentHashMap<>();

    private final AtomicLong totalConnects = new AtomicLong();
    private final AtomicLong totalDisconnects = new AtomicLong();
    private final AtomicLong totalSubscriptions = new AtomicLong();

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = accessor.getSessionId();
        String userId = resolveUserId(accessor);

        if (sessionId == null) {
            return;
        }
        if (userId == null || userId.isBlank()) {
            // Anonymous session: tracked by session id only, receives /topic/* broadcasts.
            log.debug(">> [WS SESSION] Anonymous session connected id='{}'", sessionId);
            totalConnects.incrementAndGet();
            return;
        }

        sessionOwners.put(sessionId, userId);
        userSessions.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(sessionId);
        totalConnects.incrementAndGet();

        log.info(">> [WS SESSION] User '{}' connected session='{}' ({} active session(s))",
                userId, sessionId, userSessions.get(userId).size());
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        String sessionId = event.getSessionId();
        if (sessionId == null) {
            return;
        }
        String userId = sessionOwners.remove(sessionId);
        if (userId != null) {
            Set<String> sessions = userSessions.get(userId);
            if (sessions != null) {
                sessions.remove(sessionId);
                if (sessions.isEmpty()) {
                    userSessions.remove(userId);
                    log.info(">> [WS SESSION] User '{}' is now OFFLINE (last session closed)", userId);
                } else {
                    log.info(">> [WS SESSION] User '{}' session='{}' closed ({} remaining)",
                            userId, sessionId, sessions.size());
                }
            }
        }
        totalDisconnects.incrementAndGet();
    }

    @EventListener
    public void onSubscribe(SessionSubscribeEvent event) {
        totalSubscriptions.incrementAndGet();
    }

    @EventListener
    public void onUnsubscribe(SessionUnsubscribeEvent event) {
        totalSubscriptions.decrementAndGet();
    }

    /**
     * @return true when the user has at least one live STOMP session and a push is worth sending.
     */
    public boolean isOnline(String userId) {
        if (userId == null || userId.isBlank()) {
            return false;
        }
        Set<String> sessions = userSessions.get(userId);
        return sessions != null && !sessions.isEmpty();
    }

    /** @return number of live sessions for a user (0 when offline). */
    public int sessionCount(String userId) {
        if (userId == null || userId.isBlank()) {
            return 0;
        }
        Set<String> sessions = userSessions.get(userId);
        return sessions == null ? 0 : sessions.size();
    }

    /** @return number of distinct users currently online. */
    public int onlineUserCount() {
        return userSessions.size();
    }

    /** @return total live STOMP sessions across all users. */
    public int activeSessionCount() {
        return sessionOwners.size();
    }

    public long totalConnects() {
        return totalConnects.get();
    }

    public long totalDisconnects() {
        return totalDisconnects.get();
    }

    public long activeSubscriptionCount() {
        return Math.max(0, totalSubscriptions.get());
    }

    /** Immutable snapshot for diagnostics/actuator exposure. */
    public Map<String, Object> snapshot() {
        return Map.of(
                "onlineUsers", onlineUserCount(),
                "activeSessions", activeSessionCount(),
                "activeSubscriptions", activeSubscriptionCount(),
                "totalConnects", totalConnects(),
                "totalDisconnects", totalDisconnects(),
                "connectedAt", Instant.now().toString()
        );
    }

    /** @return the set of session ids for a user, never null. */
    public Set<String> sessionsOf(String userId) {
        Set<String> sessions = userSessions.get(userId);
        return sessions == null ? Collections.emptySet() : Collections.unmodifiableSet(sessions);
    }

    private String resolveUserId(StompHeaderAccessor accessor) {
        if (accessor.getUser() != null && accessor.getUser().getName() != null) {
            return accessor.getUser().getName();
        }
        Map<String, Object> attributes = accessor.getSessionAttributes();
        if (attributes != null && attributes.get("userId") instanceof String devUserId) {
            return devUserId;
        }
        return null;
    }
}
