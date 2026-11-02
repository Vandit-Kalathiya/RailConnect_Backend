package com.railconnect.api_gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.api_gateway.util.JwtUtils;
import com.railconnect.common.constant.SecurityConstants;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import javax.crypto.SecretKey;
import java.util.Base64;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AuthenticationFilterTest {

    /** Test-only key. Structurally valid base64 (>=64 bytes for HS512) but intentionally fake. */
    private static final String SECRET = "UkFJTENPTk5FQ1RfVEVTVF9PTkxZX0dBVEVXQVlfRklMVEVSX0RPX05PVF9VU0VfSU5fUFJPRFVDVElPTl9fX19fX19fX19fX19fX19fX19f";

    private JwtUtils jwtUtils;
    private AuthenticationFilter authenticationFilter;

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils();
        ReflectionTestUtils.setField(jwtUtils, "primarySecretConfig", SECRET);
        ReflectionTestUtils.setField(jwtUtils, "secretVersion", "v1");
        jwtUtils.init();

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
    void testValidTokenForwardsUserHeadersAndStripsSpoofedHeaders() {
        byte[] keyBytes = Base64.getDecoder().decode(SECRET);
        SecretKey key = Keys.hmacShaKeyFor(keyBytes);

        String token = Jwts.builder()
                .subject("user-999")
                .claim(SecurityConstants.CLAIM_USER_ID, "user-999")
                .claim(SecurityConstants.CLAIM_EMAIL, "test@railconnect.com")
                .claim(SecurityConstants.CLAIM_ROLES, "ROLE_USER")
                .claim(SecurityConstants.CLAIM_MFA_VERIFIED, true)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 900000))
                .signWith(key, Jwts.SIG.HS512)
                .compact();

        GatewayFilter filter = authenticationFilter.apply(new AuthenticationFilter.Config());

        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/users/999")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header(SecurityConstants.USER_ROLES_HEADER, "ROLE_ADMIN_SPOOFED") // Attacker attempting spoofing
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = mutatedExchange -> {
            assertEquals("user-999", mutatedExchange.getRequest().getHeaders().getFirst(SecurityConstants.USER_ID_HEADER));
            assertEquals("test@railconnect.com", mutatedExchange.getRequest().getHeaders().getFirst(SecurityConstants.USER_EMAIL_HEADER));
            assertEquals("ROLE_USER", mutatedExchange.getRequest().getHeaders().getFirst(SecurityConstants.USER_ROLES_HEADER)); // Verified, not spoofed
            assertEquals("true", mutatedExchange.getRequest().getHeaders().getFirst(SecurityConstants.MFA_VERIFIED_HEADER));
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();
    }

    @Test
    void testPublicAuthRouteBypassesAuthAndStripsSpoofedHeaders() {
        GatewayFilter filter = authenticationFilter.apply(new AuthenticationFilter.Config());

        MockServerHttpRequest request = MockServerHttpRequest.post("/api/v1/auth/login")
                .header(SecurityConstants.USER_ID_HEADER, "spoofed-user")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = mutatedExchange -> {
            assertNull(mutatedExchange.getRequest().getHeaders().getFirst(SecurityConstants.USER_ID_HEADER));
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();
    }
}
