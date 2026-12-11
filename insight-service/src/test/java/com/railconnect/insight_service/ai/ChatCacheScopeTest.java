package com.railconnect.insight_service.ai;

import com.railconnect.insight_service.ai.policy.AiIntent;
import com.railconnect.insight_service.ai.policy.AiIntentClassifier;
import com.railconnect.insight_service.ai.rag.SemanticCacheScope;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the semantic cache is scoped on the live chat path (T21).
 * <p>
 * The gap this closes: {@code applySemanticCache} attached the cache advisor to <em>every</em>
 * conversational request with no scope check. A semantic cache matches on meaning, so it would
 * return one passenger's answer to another passenger's similar-sounding question — harmless for a
 * baggage-allowance FAQ, a data leak for a PNR lookup.
 * <p>
 * The decision is now made per request from the classified intent, and a classification failure is
 * treated as <b>not cacheable</b>, so an unrecognised query is never shared between users.
 */
@DisplayName("Chat cache scoping")
class ChatCacheScopeTest {

    private final SemanticCacheScope scope = new SemanticCacheScope();
    private final AiIntentClassifier classifier = new AiIntentClassifier();

    /** Mirrors AiChatService.isCacheable, which is the path a real request takes. */
    private boolean wouldCache(String message) {
        return scope.isCacheable(classifier.classify(message));
    }

    @Test
    @DisplayName("a PNR question is never cached")
    void pnrQuestionIsNotCached() {
        // Two passengers asking about their own PNRs produce near-identical embeddings. Caching one
        // and serving it to the other discloses a booking.
        assertFalse(wouldCache("What is the status of PNR 2849102847?"));
    }

    @Test
    @DisplayName("a live availability question is never cached")
    void liveAvailabilityIsNotCached() {
        assertFalse(wouldCache("Are there seats on 12951 tomorrow?"));
    }

    @Test
    @DisplayName("a policy question is cached")
    void policyQuestionIsCached() {
        // The same answer for everyone, so a cache hit is correct rather than a leak.
        assertTrue(wouldCache("What is the cancellation policy?"));
    }

    @Test
    @DisplayName("a station question is cached")
    void stationQuestionIsCached() {
        // Phrased to reach STATION_INFO: RAILWAY_POLICY is matched first, so a phrase containing a
        // policy keyword (like "facilities") would classify as a policy question instead.
        assertTrue(wouldCache("Which station code is NDLS?"));
    }

    @Test
    @DisplayName("an out-of-scope question is never cached")
    void outOfScopeIsNotCached() {
        assertFalse(wouldCache("Write me a poem about trains"));
    }

    @Test
    @DisplayName("the scope is an allowlist, so a new intent is not cached by default")
    void scopeIsAnAllowlist() {
        // Every intent must be explicitly classified. A blocklist would silently cache the first
        // personalized intent added after this code was written.
        for (AiIntent intent : AiIntent.values()) {
            boolean cacheable = scope.isCacheable(intent);
            if (intent == AiIntent.RAILWAY_POLICY || intent == AiIntent.STATION_INFO) {
                assertTrue(cacheable, intent + " should be cacheable");
            } else {
                assertFalse(cacheable, intent + " must not be cacheable");
            }
        }
    }

    @Test
    @DisplayName("a null intent is not cached")
    void nullIntentIsNotCached() {
        // Failing closed: an unclassified query is not known to be safe to share.
        assertFalse(scope.isCacheable(null));
    }
}
