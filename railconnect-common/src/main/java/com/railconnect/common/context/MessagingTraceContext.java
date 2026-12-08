package com.railconnect.common.context;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Propagates trace and correlation context across messaging boundaries.
 * <p>
 * The event envelope already carried a {@code correlationId} in its body, but that only helps a
 * consumer that can parse the payload. Transport headers travel independently, so a record that
 * fails deserialization can still be traced — which is exactly the case where tracing matters most.
 * <p>
 * Deliberately expressed in terms of plain strings and a {@link Map} rather than Kafka's
 * {@code Headers} type. Adding {@code kafka-clients} to {@code railconnect-common} would impose
 * Kafka on all nine services, including the ones that never publish an event; a single-service
 * convenience is not worth an architectural cost paid everywhere.
 */
public final class MessagingTraceContext {

    public static final String TRACEPARENT_HEADER = "traceparent";
    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";

    private MessagingTraceContext() {
    }

    /**
     * Returns the headers to attach to an outgoing message.
     *
     * @return a mutable map of header name to UTF-8 bytes; empty when no trace is active, so a
     *         producer running outside a request does not stamp empty headers
     */
    public static Map<String, byte[]> headersToPropagate() {
        Map<String, byte[]> headers = new java.util.HashMap<>();
        String traceId = TraceContext.getTraceId();
        if (traceId != null) {
            headers.put(TRACEPARENT_HEADER,
                    TraceContext.format(traceId, TraceContext.newSpanId()).getBytes(StandardCharsets.UTF_8));
        }
        String correlationId = CorrelationContext.getCorrelationId();
        if (correlationId != null && !correlationId.isBlank()) {
            headers.put(CORRELATION_ID_HEADER, correlationId.getBytes(StandardCharsets.UTF_8));
        }
        return headers;
    }

    /**
     * Restores context from inbound message headers.
     * <p>
     * Callers must pair this with {@link TraceContext#clear()} and {@link CorrelationContext#clear()},
     * because consumer threads are pooled and reused between messages.
     */
    public static void restoreFromHeaders(Map<String, byte[]> headers) {
        if (headers == null || headers.isEmpty()) {
            return;
        }
        String traceId = TraceContext.parseTraceId(asString(headers.get(TRACEPARENT_HEADER)));
        if (traceId != null) {
            // Continue the producer's trace with a fresh span: the consumer's work is a new unit,
            // not the same span as the producer's send.
            TraceContext.set(traceId, TraceContext.newSpanId());
        }
        String correlationId = asString(headers.get(CORRELATION_ID_HEADER));
        if (correlationId != null && !correlationId.isBlank()) {
            CorrelationContext.setCorrelationId(correlationId);
        }
    }

    /** @return the header value as a string, or null when absent. */
    public static String asString(byte[] value) {
        return value != null ? new String(value, StandardCharsets.UTF_8) : null;
    }
}
