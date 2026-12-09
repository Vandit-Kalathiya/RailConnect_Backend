package com.railconnect.insight_service.journey;

import java.time.Duration;
import java.time.Instant;

/**
 * One fact about a journey, with the provenance needed to judge how much to trust it.
 * <p>
 * Every fact carries where it came from, when that source observed it, when we fetched it, and how
 * old it is. The blueprint's rule is that a stale reading presented as live is worse than no reading
 * at all — which is only enforceable if freshness travels with the value rather than being assumed.
 *
 * @param value       the fact itself; null when unavailable
 * @param source      the authoritative system it came from
 * @param sourceAsOf  when that system observed it; null when the source does not report this
 * @param retrievedAt when this service fetched it
 * @param available   false when the source could not be reached or returned nothing
 * @param <T>         the fact's type
 */
public record Fact<T>(
        T value,
        String source,
        Instant sourceAsOf,
        Instant retrievedAt,
        boolean available) {

    /** A fact that could not be retrieved. Never carries a fabricated placeholder value. */
    public static <T> Fact<T> unavailable(String source, Instant retrievedAt) {
        return new Fact<>(null, source, null, retrievedAt, false);
    }

    /** A fact retrieved successfully. */
    public static <T> Fact<T> of(T value, String source, Instant sourceAsOf, Instant retrievedAt) {
        return new Fact<>(value, source, sourceAsOf, retrievedAt, value != null);
    }

    /**
     * @return how long ago the source observed this fact, or null when the source does not report it
     *         or the fact is unavailable. Callers should treat null as "freshness unknown", never
     *         as "fresh".
     */
    public Duration age(Instant now) {
        return sourceAsOf != null ? Duration.between(sourceAsOf, now) : null;
    }

    /**
     * @return true when the source observed this fact within {@code maxAge}.
     *         An unknown age is <b>not</b> treated as fresh: the point of tracking freshness is to
     *         avoid presenting an unverified reading as current.
     */
    public boolean isFreshWithin(Duration maxAge, Instant now) {
        Duration factAge = age(now);
        return factAge != null && !factAge.isNegative() && factAge.compareTo(maxAge) <= 0;
    }
}
