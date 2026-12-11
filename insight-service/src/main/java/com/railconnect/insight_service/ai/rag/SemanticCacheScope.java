package com.railconnect.insight_service.ai.rag;

import com.railconnect.insight_service.ai.policy.AiIntent;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Decides whether a query may be served from the semantic cache, and under what key (T21).
 * <p>
 * A semantic cache matches on <em>meaning</em>, so it will happily return one passenger's answer to
 * another passenger's similar-sounding question. That is harmless for "what is the baggage
 * allowance?" and a data leak for "what is the status of my PNR?". The cache is therefore restricted
 * to non-personalized intents, and everything else bypasses it entirely.
 * <p>
 * The key includes locale, knowledge version and prompt version, so a cached answer is invalidated
 * when any of the three changes. Serving an answer derived from a superseded policy, or from an
 * older prompt, would be worse than a cache miss.
 */
@Component
public class SemanticCacheScope {

    /**
     * Whether this query may be cached.
     * <p>
     * Allowlist, not blocklist: a new intent is uncached until someone decides it is safe. A
     * blocklist would silently cache the first personalized intent added after this code was written.
     */
    public boolean isCacheable(AiIntent intent) {
        if (intent == null) {
            return false;
        }
        return switch (intent) {
            // Policy and facility questions have the same answer for everyone: "what is the baggage
            // allowance?" does not depend on who is asking.
            case RAILWAY_POLICY, STATION_INFO -> true;
            // Everything else is personalized, live, or both. Never cached.
            case BOOKING_PNR, TRAIN_SEARCH, TRAIN_STATUS, OUT_OF_SCOPE -> false;
        };
    }

    /**
     * Builds the cache key.
     * <p>
     * Locale is included because the same question in two languages is two different answers.
     * Knowledge and prompt versions are included so a re-ingestion or a prompt change invalidates
     * cached results rather than leaving stale guidance in place until the TTL expires.
     */
    public String cacheKey(String normalizedQuery, String locale, long knowledgeVersion,
                           String promptVersion) {
        String material = String.join("|",
                nullSafe(normalizedQuery),
                nullSafe(locale),
                Long.toString(knowledgeVersion),
                nullSafe(promptVersion));
        return "railconnect:ai:semcache:" + sha256(material);
    }

    /**
     * Normalizes a query for keying.
     * <p>
     * Lowercases and collapses whitespace so trivial formatting differences hit the same entry. It
     * deliberately does not attempt stemming: over-normalizing risks mapping two genuinely different
     * questions onto one key, and a wrong cache hit is worse than a miss.
     */
    public String normalize(String query) {
        if (query == null) {
            return "";
        }
        return query.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static String nullSafe(String value) {
        return value != null ? value : "";
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
