package com.railconnect.common.context;

import java.util.UUID;

/**
 * W3C Trace Context, propagated across HTTP and Kafka.
 * <p>
 * This is a deliberately minimal implementation of the <a
 * href="https://www.w3.org/TR/trace-context/">W3C Trace Context</a> header format rather than a
 * dependency on a full tracing SDK. The services only need the identifiers to be <em>propagated and
 * logged consistently</em>; adopting an agent-based tracer is a separate decision that should not be
 * forced by the need to correlate a request across service boundaries.
 * <p>
 * The format is {@code traceparent: 00-<32 hex trace-id>-<16 hex parent-id>-<2 hex flags>}. Following
 * the standard means these headers interoperate with any W3C-compatible collector added later,
 * instead of inventing a private format that would have to be migrated.
 */
public final class TraceContext {

    /** W3C header name. */
    public static final String TRACEPARENT_HEADER = "traceparent";

    /** Vendor-specific header for baggage-style values we control. */
    public static final String TRACESTATE_HEADER = "tracestate";

    private static final String VERSION = "00";
    private static final String SAMPLED_FLAGS = "01";
    private static final String NOT_SAMPLED_FLAGS = "00";

    /** All-zero ids are invalid per the spec and must be rejected. */
    private static final String INVALID_TRACE_ID = "00000000000000000000000000000000";
    private static final String INVALID_SPAN_ID = "0000000000000000";

    private static final ThreadLocal<String> TRACE_ID = new ThreadLocal<>();
    private static final ThreadLocal<String> SPAN_ID = new ThreadLocal<>();

    private TraceContext() {
    }

    /** @return a new 32-hex-character trace id. */
    public static String newTraceId() {
        return hex(UUID.randomUUID().toString().replace("-", ""), 32);
    }

    /** @return a new 16-hex-character span id. */
    public static String newSpanId() {
        return hex(UUID.randomUUID().toString().replace("-", ""), 16);
    }

    /**
     * Parses a {@code traceparent} header.
     *
     * @return the trace id when the header is well formed, otherwise null. A malformed header is
     *         rejected rather than partially trusted, so a bad value cannot poison the trace.
     */
    public static String parseTraceId(String traceparent) {
        if (traceparent == null || traceparent.isBlank()) {
            return null;
        }
        String[] parts = traceparent.trim().split("-");
        if (parts.length < 4) {
            return null;
        }
        String traceId = parts[1];
        String spanId = parts[2];
        if (!isValidTraceId(traceId) || !isValidSpanId(spanId)) {
            return null;
        }
        return traceId;
    }

    /** Parses the parent span id from a {@code traceparent} header, or null when malformed. */
    public static String parseParentSpanId(String traceparent) {
        if (traceparent == null || traceparent.isBlank()) {
            return null;
        }
        String[] parts = traceparent.trim().split("-");
        if (parts.length < 4 || !isValidSpanId(parts[2])) {
            return null;
        }
        return parts[2];
    }

    /**
     * Builds a {@code traceparent} value.
     *
     * @param traceId 32 hex characters; a new one is generated when null or invalid
     * @param spanId  16 hex characters; a new one is generated when null or invalid
     */
    public static String format(String traceId, String spanId) {
        String effectiveTraceId = isValidTraceId(traceId) ? traceId : newTraceId();
        String effectiveSpanId = isValidSpanId(spanId) ? spanId : newSpanId();
        return VERSION + "-" + effectiveTraceId + "-" + effectiveSpanId + "-" + SAMPLED_FLAGS;
    }

    /** Builds a {@code traceparent} for a known trace id with a fresh span id. */
    public static String formatWithNewSpan(String traceId) {
        return format(traceId, newSpanId());
    }

    /** Binds the current trace and span for the duration of a request. */
    public static void set(String traceId, String spanId) {
        if (traceId != null) {
            TRACE_ID.set(traceId);
        }
        if (spanId != null) {
            SPAN_ID.set(spanId);
        }
    }

    /** @return the current trace id, or null when no trace is active. */
    public static String getTraceId() {
        return TRACE_ID.get();
    }

    /** @return the current span id, or null when no trace is active. */
    public static String getSpanId() {
        return SPAN_ID.get();
    }

    public static void clear() {
        TRACE_ID.remove();
        SPAN_ID.remove();
    }

    // ---------------------------------------------------------------- validation

    /** A trace id is 32 lowercase hex characters and must not be all zeros. */
    public static boolean isValidTraceId(String traceId) {
        return traceId != null
                && traceId.length() == 32
                && isLowerHex(traceId)
                && !INVALID_TRACE_ID.equals(traceId);
    }

    /** A span id is 16 lowercase hex characters and must not be all zeros. */
    public static boolean isValidSpanId(String spanId) {
        return spanId != null
                && spanId.length() == 16
                && isLowerHex(spanId)
                && !INVALID_SPAN_ID.equals(spanId);
    }

    private static boolean isLowerHex(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
            if (!hex) {
                return false;
            }
        }
        return true;
    }

    /** Truncates or pads a hex string to the required width, so ids always have the right shape. */
    private static String hex(String value, int width) {
        if (value.length() >= width) {
            return value.substring(0, width);
        }
        StringBuilder sb = new StringBuilder(value);
        while (sb.length() < width) {
            sb.append('0');
        }
        return sb.toString();
    }
}
