package com.railconnect.common.context;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies W3C Trace Context parsing, formatting and propagation.
 * <p>
 * The format is followed exactly rather than invented, so these headers interoperate with any
 * W3C-compatible collector added later instead of requiring a migration.
 */
class TraceContextTest {

    @AfterEach
    void tearDown() {
        TraceContext.clear();
        CorrelationContext.clear();
    }

    // ------------------------------------------------------------ id generation and validity

    @Test
    void generatedIdsHaveTheCorrectWidth() {
        String traceId = TraceContext.newTraceId();
        String spanId = TraceContext.newSpanId();

        assertEquals(32, traceId.length());
        assertEquals(16, spanId.length());
        assertTrue(TraceContext.isValidTraceId(traceId));
        assertTrue(TraceContext.isValidSpanId(spanId));
    }

    @Test
    void allZeroIdsAreRejected() {
        // The spec forbids all-zero ids; accepting them would make every such trace indistinguishable.
        assertFalse(TraceContext.isValidTraceId("00000000000000000000000000000000"));
        assertFalse(TraceContext.isValidSpanId("0000000000000000"));
    }

    @Test
    void uppercaseHexIsRejected() {
        // The spec requires lowercase hex.
        assertFalse(TraceContext.isValidTraceId("0123456789ABCDEF0123456789ABCDEF"));
    }

    @Test
    void wrongLengthIsRejected() {
        assertFalse(TraceContext.isValidTraceId("abc"));
        assertFalse(TraceContext.isValidTraceId("0123456789abcdef0123456789abcdef00"));
        assertFalse(TraceContext.isValidSpanId("0123456789abcdef00"));
    }

    // ------------------------------------------------------------ formatting

    @Test
    void formatProducesAWellFormedTraceparent() {
        String traceId = "0123456789abcdef0123456789abcdef";
        String spanId = "0123456789abcdef";

        String traceparent = TraceContext.format(traceId, spanId);

        assertEquals("00-" + traceId + "-" + spanId + "-01", traceparent);
        assertEquals(55, traceparent.length(), "W3C traceparent is a fixed 55 characters");
    }

    @Test
    void formatGeneratesMissingIds() {
        String traceparent = TraceContext.format(null, null);
        String[] parts = traceparent.split("-");

        assertEquals(4, parts.length);
        assertTrue(TraceContext.isValidTraceId(parts[1]));
        assertTrue(TraceContext.isValidSpanId(parts[2]));
    }

    // ------------------------------------------------------------ parsing

    @Test
    void aValidTraceparentIsParsed() {
        String traceId = "4bf92f3577b34da6a3ce929d0e0e4736";
        String spanId = "00f067aa0ba902b7";
        String traceparent = "00-" + traceId + "-" + spanId + "-01";

        assertEquals(traceId, TraceContext.parseTraceId(traceparent));
        assertEquals(spanId, TraceContext.parseParentSpanId(traceparent));
    }

    @Test
    void aMalformedTraceparentIsRejectedRatherThanPartiallyTrusted() {
        assertNull(TraceContext.parseTraceId(null));
        assertNull(TraceContext.parseTraceId(""));
        assertNull(TraceContext.parseTraceId("garbage"));
        assertNull(TraceContext.parseTraceId("00-tooshort-00f067aa0ba902b7-01"));
        assertNull(TraceContext.parseTraceId("00-00000000000000000000000000000000-00f067aa0ba902b7-01"),
                "an all-zero trace id is invalid");
        assertNull(TraceContext.parseTraceId("00-4bf92f3577b34da6a3ce929d0e0e4736-0000000000000000-01"),
                "an all-zero span id is invalid");
    }

    @Test
    void anUnknownVersionIsStillParsed() {
        // Forward compatibility: a future version prefix should not break parsing outright.
        String traceId = "4bf92f3577b34da6a3ce929d0e0e4736";
        assertEquals(traceId, TraceContext.parseTraceId("01-" + traceId + "-00f067aa0ba902b7-01"));
    }

    // ------------------------------------------------------------ thread binding

    @Test
    void contextCanBeSetAndRead() {
        TraceContext.set("4bf92f3577b34da6a3ce929d0e0e4736", "00f067aa0ba902b7");

        assertEquals("4bf92f3577b34da6a3ce929d0e0e4736", TraceContext.getTraceId());
        assertEquals("00f067aa0ba902b7", TraceContext.getSpanId());
    }

    @Test
    void clearRemovesTheContext() {
        TraceContext.set("4bf92f3577b34da6a3ce929d0e0e4736", "00f067aa0ba902b7");
        TraceContext.clear();

        assertNull(TraceContext.getTraceId());
        assertNull(TraceContext.getSpanId());
    }

    // ------------------------------------------------------------ messaging propagation

    @Test
    void headersCarryTheCurrentTrace() {
        String traceId = "4bf92f3577b34da6a3ce929d0e0e4736";
        TraceContext.set(traceId, "00f067aa0ba902b7");
        CorrelationContext.setCorrelationId("corr-123");

        Map<String, byte[]> headers = MessagingTraceContext.headersToPropagate();

        assertNotNull(headers.get(MessagingTraceContext.TRACEPARENT_HEADER));
        assertEquals(traceId, TraceContext.parseTraceId(
                MessagingTraceContext.asString(headers.get(MessagingTraceContext.TRACEPARENT_HEADER))));
        assertEquals("corr-123", MessagingTraceContext.asString(
                headers.get(MessagingTraceContext.CORRELATION_ID_HEADER)));
    }

    @Test
    void noHeadersAreProducedWithoutAnActiveTrace() {
        // A producer running outside a request must not stamp empty headers.
        assertTrue(MessagingTraceContext.headersToPropagate().isEmpty());
    }

    @Test
    void restoringHeadersContinuesTheTraceWithAFreshSpan() {
        String traceId = "4bf92f3577b34da6a3ce929d0e0e4736";
        String parentSpan = "00f067aa0ba902b7";
        Map<String, byte[]> headers = Map.of(
                MessagingTraceContext.TRACEPARENT_HEADER,
                TraceContext.format(traceId, parentSpan).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                MessagingTraceContext.CORRELATION_ID_HEADER,
                "corr-456".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        MessagingTraceContext.restoreFromHeaders(headers);

        assertEquals(traceId, TraceContext.getTraceId(), "the trace must continue across the boundary");
        assertNotNull(TraceContext.getSpanId());
        assertFalse(parentSpan.equals(TraceContext.getSpanId()),
                "the consumer's work is a new span, not the producer's send");
        assertEquals("corr-456", CorrelationContext.getCorrelationId());
    }

    @Test
    void restoringAbsentHeadersIsANoOp() {
        MessagingTraceContext.restoreFromHeaders(Map.of());
        assertNull(TraceContext.getTraceId());

        MessagingTraceContext.restoreFromHeaders(null);
        assertNull(TraceContext.getTraceId());
    }

    @Test
    void aMalformedInboundHeaderDoesNotSetATrace() {
        MessagingTraceContext.restoreFromHeaders(Map.of(
                MessagingTraceContext.TRACEPARENT_HEADER,
                "not-a-traceparent".getBytes(java.nio.charset.StandardCharsets.UTF_8)));

        assertNull(TraceContext.getTraceId());
    }
}
