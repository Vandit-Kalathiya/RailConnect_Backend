package com.railconnect.insight_service.ai.rag;

import com.railconnect.insight_service.ai.policy.AiIntent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies semantic cache scoping.
 * <p>
 * The property that matters most: a semantic cache matches on <em>meaning</em>, so it will return one
 * passenger's answer to another passenger's similar-sounding question. That is harmless for "what is
 * the baggage allowance?" and a data leak for "what is the status of my PNR?". The cache is therefore
 * an allowlist, and every personalized or live intent bypasses it.
 */
@DisplayName("Semantic cache scope")
class SemanticCacheScopeTest {

    private final SemanticCacheScope scope = new SemanticCacheScope();

    // ------------------------------------------------------------ cache bypass

    @Test
    @DisplayName("a personalized PNR query is never cached")
    void pnrQueryIsNeverCached() {
        // Two passengers asking about their own PNRs produce near-identical embeddings; caching one
        // and serving it to the other would disclose a booking.
        assertFalse(scope.isCacheable(AiIntent.BOOKING_PNR));
    }

    @Test
    @DisplayName("live queries are never cached")
    void liveQueriesAreNeverCached() {
        assertFalse(scope.isCacheable(AiIntent.TRAIN_SEARCH), "seat availability changes continuously");
        assertFalse(scope.isCacheable(AiIntent.TRAIN_STATUS), "a delay status is live data");
    }

    @Test
    @DisplayName("out-of-scope queries are never cached")
    void outOfScopeIsNeverCached() {
        assertFalse(scope.isCacheable(AiIntent.OUT_OF_SCOPE));
    }

    @Test
    @DisplayName("a null intent is not cached")
    void nullIntentIsNotCached() {
        // Failing closed: an unclassified query is not known to be safe.
        assertFalse(scope.isCacheable(null));
    }

    @Test
    @DisplayName("policy and station questions are cacheable")
    void policyAndStationAreCacheable() {
        // These have the same answer for everyone, so a cache hit is correct rather than a leak.
        assertTrue(scope.isCacheable(AiIntent.RAILWAY_POLICY));
        assertTrue(scope.isCacheable(AiIntent.STATION_INFO));
    }

    @Test
    @DisplayName("every intent is explicitly classified")
    void everyIntentIsClassified() {
        // An allowlist switch with no default forces a decision for each intent, so a newly added
        // intent cannot silently inherit caching behaviour.
        for (AiIntent intent : AiIntent.values()) {
            // No assertion on the value; the point is that this does not throw, proving every
            // constant is handled by the switch.
            scope.isCacheable(intent);
        }
    }

    // ------------------------------------------------------------ key composition

    @Test
    @DisplayName("the key changes when the knowledge version changes")
    void keyChangesWithKnowledgeVersion() {
        String before = scope.cacheKey("baggage allowance", "en", 1L, "concierge@1.0.0");
        String after = scope.cacheKey("baggage allowance", "en", 2L, "concierge@1.0.0");

        // A re-ingestion changes the knowledge the answer derives from, so a cached answer from the
        // previous version must not be served.
        assertNotEquals(before, after);
    }

    @Test
    @DisplayName("the key changes when the prompt version changes")
    void keyChangesWithPromptVersion() {
        String before = scope.cacheKey("baggage allowance", "en", 1L, "concierge@1.0.0");
        String after = scope.cacheKey("baggage allowance", "en", 1L, "concierge@2.0.0");

        assertNotEquals(before, after);
    }

    @Test
    @DisplayName("the key changes with locale")
    void keyChangesWithLocale() {
        String english = scope.cacheKey("baggage allowance", "en", 1L, "concierge@1.0.0");
        String hindi = scope.cacheKey("baggage allowance", "hi", 1L, "concierge@1.0.0");

        // The same question in two languages is two different answers.
        assertNotEquals(english, hindi);
    }

    @Test
    @DisplayName("identical inputs produce an identical key")
    void keyIsStable() {
        assertEquals(
                scope.cacheKey("baggage allowance", "en", 1L, "concierge@1.0.0"),
                scope.cacheKey("baggage allowance", "en", 1L, "concierge@1.0.0"));
    }

    @Test
    @DisplayName("the key is namespaced and hashed")
    void keyIsNamespacedAndHashed() {
        String key = scope.cacheKey("baggage allowance", "en", 1L, "concierge@1.0.0");

        assertTrue(key.startsWith("railconnect:ai:semcache:"));
        // The query must not appear verbatim: a cache key is often logged, and a raw query could
        // contain a PNR or personal detail.
        assertFalse(key.contains("baggage"));
    }

    // ------------------------------------------------------------ normalization

    @Test
    @DisplayName("normalization ignores case and whitespace")
    void normalizationIgnoresCaseAndWhitespace() {
        assertEquals("baggage allowance", scope.normalize("  Baggage   ALLOWANCE  "));
        assertEquals("baggage allowance", scope.normalize("baggage allowance"));
    }

    @Test
    @DisplayName("normalization does not stem, so different questions stay distinct")
    void normalizationDoesNotOverCollapse() {
        // Over-normalizing would map two genuinely different questions onto one key, and a wrong
        // cache hit is worse than a miss.
        assertNotEquals(scope.normalize("cancellation policy"), scope.normalize("cancellation charges"));
    }

    @Test
    @DisplayName("normalization handles null and blank")
    void normalizationHandlesNullAndBlank() {
        assertEquals("", scope.normalize(null));
        assertEquals("", scope.normalize("   "));
    }

    @Test
    @DisplayName("trivially different queries share a cache key")
    void triviallyDifferentQueriesShareAKey() {
        String a = scope.cacheKey(scope.normalize("What is the baggage allowance?"), "en", 1L, "p@1.0.0");
        String b = scope.cacheKey(scope.normalize("what is the baggage allowance?"), "en", 1L, "p@1.0.0");

        assertEquals(a, b, "formatting differences should hit the same entry");
    }
}
