package com.railconnect.notification_service.realtime;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

/**
 * Issues a monotonic, per-user sequence number used as the client's delivery cursor.
 *
 * <p>The cursor is what makes "I missed notifications while offline" detectable. On reconnect
 * the client sends the highest sequence it has seen; the server can then replay or the client
 * can reconcile from the REST inbox. Without it, gaps are invisible and the client silently
 * shows stale data.
 *
 * <p>Per-user counters are held in a {@link java.util.concurrent.ConcurrentHashMap} of
 * {@link AtomicLong}. Entries are intentionally retained rather than evicted: a cursor that
 * resets to zero would make the client believe it is far behind and trigger a needless full
 * resync. The map is bounded by the number of distinct users that have received a push.
 *
 * <p>Note on scale: this is a per-instance cursor. Behind multiple replicas a shared counter
 * (Redis {@code INCR}, or the Kafka partition offset) is the correct source of truth; the
 * interface here is deliberately narrow so that swap is a single implementation change.
 */
public class SequenceGenerator {

    private final java.util.Map<String, AtomicLong> counters = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * @param scope the cursor scope (user id for private streams, a topic key for broadcasts)
     * @return the next sequence for that scope, starting at 1
     */
    public long next(String scope) {
        String key = (scope == null || scope.isBlank()) ? "__global__" : scope;
        return counters.computeIfAbsent(key, k -> new AtomicLong(0)).incrementAndGet();
    }

    /** @return the last issued sequence for a scope, or 0 if none. */
    public long current(String scope) {
        String key = (scope == null || scope.isBlank()) ? "__global__" : scope;
        AtomicLong counter = counters.get(key);
        return counter == null ? 0 : counter.get();
    }

    /**
     * Computes, for a client-supplied cursor, whether a gap exists and how big it is.
     *
     * @param scope          cursor scope
     * @param clientSequence highest sequence the client has already processed
     * @return number of frames the client missed (0 when in sync)
     */
    public long missedSince(String scope, long clientSequence) {
        long latest = current(scope);
        return Math.max(0, latest - Math.max(0, clientSequence));
    }

    /** Applies a function to a scope's counter, used by tests and diagnostics. */
    public long compute(String scope, Function<Long, Long> fn) {
        String key = (scope == null || scope.isBlank()) ? "__global__" : scope;
        return counters.computeIfAbsent(key, k -> new AtomicLong(0))
                .updateAndGet(prev -> fn.apply(prev));
    }
}
