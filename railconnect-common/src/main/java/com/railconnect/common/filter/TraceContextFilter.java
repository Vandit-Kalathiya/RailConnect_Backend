package com.railconnect.common.filter;

import com.railconnect.common.context.TraceContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Extracts an inbound W3C {@code traceparent} and binds it for the request, or starts a new trace.
 * <p>
 * Runs at the highest precedence so the trace is available to every later filter and to the
 * correlation filter, which reads it to keep the log correlation id aligned with the trace.
 * <p>
 * A malformed header is replaced with a fresh trace rather than rejected: the request itself is
 * valid, and refusing it would turn a bad tracing header into an outage.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceContextFilter extends OncePerRequestFilter {

    private static final String MDC_TRACE = "traceId";
    private static final String MDC_SPAN = "spanId";

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String inbound = request.getHeader(TraceContext.TRACEPARENT_HEADER);
        String traceId = TraceContext.parseTraceId(inbound);
        if (traceId == null) {
            traceId = TraceContext.newTraceId();
        }
        String spanId = TraceContext.newSpanId();

        TraceContext.set(traceId, spanId);
        MDC.put(MDC_TRACE, traceId);
        MDC.put(MDC_SPAN, spanId);
        // Echo the trace back so a client can correlate its own logs with ours.
        response.setHeader(TraceContext.TRACEPARENT_HEADER, TraceContext.format(traceId, spanId));

        try {
            filterChain.doFilter(request, response);
        } finally {
            TraceContext.clear();
            MDC.remove(MDC_TRACE);
            MDC.remove(MDC_SPAN);
        }
    }
}
