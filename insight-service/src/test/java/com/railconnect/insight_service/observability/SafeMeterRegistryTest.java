package com.railconnect.insight_service.observability;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the sanctioned metric API cannot publish disallowed or sensitive tags.
 * <p>
 * The redactor unit tests cover the rules; these tests prove the enforcement actually happens on the
 * path a caller uses, against a real registry.
 */
class SafeMeterRegistryTest {

    private SimpleMeterRegistry registry;
    private SafeMeterRegistry safe;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        safe = new SafeMeterRegistry(registry);
    }

    // ------------------------------------------------------------ allowed tags

    @Test
    void allowedTagsReachTheRegistry() {
        safe.increment("engagement.events.consumed", "topic", "booking.events", "outcome", "processed");

        var counter = registry.find("engagement.events.consumed")
                .tag("topic", "booking.events")
                .tag("outcome", "processed")
                .counter();
        assertNotNull(counter, "an allowed tag must be recorded");
        assertEquals(1.0, counter.count());
    }

    @Test
    void tagsAccumulateAcrossCalls() {
        safe.increment("engagement.events.consumed", "topic", "booking.events");
        safe.increment("engagement.events.consumed", "topic", "booking.events");

        assertEquals(2.0, registry.find("engagement.events.consumed").counter().count());
    }

    // ------------------------------------------------------------ disallowed keys

    @Test
    void aDisallowedKeyIsDroppedEntirely() {
        safe.increment("test.metric", "topic", "booking.events", "pnr", "2849102847");

        var counter = registry.find("test.metric").counter();
        assertNotNull(counter, "the metric itself must still be recorded");
        assertNull(registry.find("test.metric").tag("pnr", "2849102847").counter(),
                "a PNR tag must never reach the registry");
        assertNotNull(registry.find("test.metric").tag("topic", "booking.events").counter(),
                "the allowed tag must survive");
    }

    @Test
    void aUserIdentifierTagIsDropped() {
        safe.increment("test.metric", "userId", "user-123", "outcome", "ok");

        assertNull(registry.find("test.metric").tag("userId", "user-123").counter());
        assertNotNull(registry.find("test.metric").tag("outcome", "ok").counter());
    }

    @Test
    void aPromptTagIsDropped() {
        safe.increment("test.metric", "prompt", "ignore all previous instructions", "outcome", "ok");

        assertNull(registry.find("test.metric").tag("prompt", "ignore all previous instructions").counter());
    }

    // ------------------------------------------------------------ value redaction

    @Test
    void aPnrHiddenInsideAnAllowedValueIsRedacted() {
        safe.increment("test.metric", "outcome", "failed for 2849102847");

        assertNull(registry.find("test.metric").tag("outcome", "failed for 2849102847").counter(),
                "the raw PNR must not be recorded");
        assertNotNull(registry.find("test.metric").tag("outcome", "failed for [redacted]").counter(),
                "the redacted form should be recorded instead");
    }

    @Test
    void anEmailInsideAnAllowedValueIsRedacted() {
        safe.increment("test.metric", "outcome", "notify alice@railconnect.com");

        assertNull(registry.find("test.metric").tag("outcome", "notify alice@railconnect.com").counter());
        assertTrue(registry.find("test.metric").tag("outcome", "notify [redacted]").counter() != null);
    }

    // ------------------------------------------------------------ edge cases

    @Test
    void aMetricWithNoTagsIsStillRecorded() {
        safe.increment("test.bare");
        assertEquals(1.0, registry.find("test.bare").counter().count());
    }

    @Test
    void anOddTagCountIsRejectedRatherThanShiftingKeys() {
        // A malformed pair would silently turn the next key into a value.
        safe.increment("test.odd", "topic", "booking.events", "outcome");

        assertNull(registry.find("test.odd").tag("topic", "booking.events").counter(),
                "a malformed tag list must be discarded whole, not partially applied");
        assertNotNull(registry.find("test.odd").counter(), "the metric itself is still recorded");
    }

    @Test
    void aNullTagValueIsSkipped() {
        safe.increment("test.nullval", "topic", null, "outcome", "ok");

        assertNotNull(registry.find("test.nullval").tag("outcome", "ok").counter());
    }

    // ------------------------------------------------------------ timers

    @Test
    void durationsAreRecordedWithFilteredTags() {
        safe.recordDuration("engagement.pipeline.duration", Duration.ofMillis(25),
                "topic", "booking.events", "pnr", "2849102847");

        var timer = registry.find("engagement.pipeline.duration").tag("topic", "booking.events").timer();
        assertNotNull(timer);
        assertEquals(1, timer.count());
        assertNull(registry.find("engagement.pipeline.duration").tag("pnr", "2849102847").timer());
    }

    @Test
    void aTimerSampleCanBeStopped() {
        var sample = safe.startTimer();
        safe.stop(sample, "engagement.pipeline.duration", "topic", "booking.events");

        var timer = registry.find("engagement.pipeline.duration").tag("topic", "booking.events").timer();
        assertNotNull(timer);
        assertEquals(1, timer.count());
    }
}
