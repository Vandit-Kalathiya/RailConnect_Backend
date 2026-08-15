package com.railconnect.api_gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.api_gateway.util.JwtUtils;
import com.railconnect.common.constant.SecurityConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuthenticationFilterTest {

    private JwtUtils jwtUtils;
    private AuthenticationFilter authenticationFilter;

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils("my-test-super-secret-key-that-is-at-least-256-bits-long!", 3600000);
        authenticationFilter = new AuthenticationFilter(jwtUtils, new ObjectMapper());
    }

    @Test
    void testMissingAuthorizationHeaderReturnsUnauthorized() {
        GatewayFilter filter = authenticationFilter.apply(new AuthenticationFilter.Config());
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/users/1").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = mutatedExchange -> Mono.empty();

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void testValidTokenForwardsUserHeaders() {
        String token = jwtUtils.generateToken("user-999", "test@railconnect.com", List.of("ROLE_USER"));
        GatewayFilter filter = authenticationFilter.apply(new AuthenticationFilter.Config());

        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/users/999")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = mutatedExchange -> {
            assertEquals("user-999", mutatedExchange.getRequest().getHeaders().getFirst(SecurityConstants.USER_ID_HEADER));
            assertEquals("test@railconnect.com", mutatedExchange.getRequest().getHeaders().getFirst(SecurityConstants.USER_EMAIL_HEADER));
            assertEquals("ROLE_USER", mutatedExchange.getRequest().getHeaders().getFirst(SecurityConstants.USER_ROLES_HEADER));
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();
    }
}
