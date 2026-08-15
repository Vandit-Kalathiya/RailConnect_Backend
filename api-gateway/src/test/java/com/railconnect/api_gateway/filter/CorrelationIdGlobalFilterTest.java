package com.railconnect.api_gateway.filter;

import com.railconnect.common.constant.SecurityConstants;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CorrelationIdGlobalFilterTest {

    @Test
    void testCorrelationIdInjectedWhenMissing() {
        CorrelationIdGlobalFilter filter = new CorrelationIdGlobalFilter();
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = mutatedExchange -> {
            String correlationId = mutatedExchange.getRequest().getHeaders().getFirst(SecurityConstants.CORRELATION_ID_HEADER);
            assertNotNull(correlationId);
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        String responseCorrelationId = exchange.getResponse().getHeaders().getFirst(SecurityConstants.CORRELATION_ID_HEADER);
        assertNotNull(responseCorrelationId);
    }

    @Test
    void testCorrelationIdPreservedWhenProvided() {
        CorrelationIdGlobalFilter filter = new CorrelationIdGlobalFilter();
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/test")
                .header(SecurityConstants.CORRELATION_ID_HEADER, "custom-trace-id")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = mutatedExchange -> {
            String correlationId = mutatedExchange.getRequest().getHeaders().getFirst(SecurityConstants.CORRELATION_ID_HEADER);
            assertEquals("custom-trace-id", correlationId);
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        String responseCorrelationId = exchange.getResponse().getHeaders().getFirst(SecurityConstants.CORRELATION_ID_HEADER);
        assertEquals("custom-trace-id", responseCorrelationId);
    }
}
