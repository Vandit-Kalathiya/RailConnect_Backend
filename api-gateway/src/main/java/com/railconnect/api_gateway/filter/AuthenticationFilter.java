package com.railconnect.api_gateway.filter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.api_gateway.util.JwtUtils;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

@Component
public class AuthenticationFilter extends AbstractGatewayFilterFactory<AuthenticationFilter.Config> {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationFilter.class);
    private final JwtUtils jwtUtils;
    private final ObjectMapper objectMapper;

    public AuthenticationFilter(JwtUtils jwtUtils, ObjectMapper objectMapper) {
        super(Config.class);
        this.jwtUtils = jwtUtils;
        this.objectMapper = objectMapper;
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();

            // Allow preflight OPTIONS requests without authentication
            if (HttpMethod.OPTIONS.equals(request.getMethod())) {
                return chain.filter(exchange);
            }

            String path = request.getURI().getPath();
            String method = request.getMethod() != null ? request.getMethod().name() : "GET";
            String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);

            // Case 1: No Authorization header provided
            if (authHeader == null || authHeader.isBlank()) {
                if (isPublicPath(path, method)) {
                    return proceedWithoutAuth(request, exchange, chain);
                }
                return onError(exchange, "Authorization header is missing", HttpStatus.UNAUTHORIZED);
            }

            // Case 2: Authorization header is present - validate it
            if (!authHeader.startsWith("Bearer ")) {
                if (isPublicPath(path, method)) {
                    return proceedWithoutAuth(request, exchange, chain);
                }
                return onError(exchange, "Invalid Authorization header format. Expected 'Bearer <token>'", HttpStatus.UNAUTHORIZED);
            }

            String token = authHeader.substring(7).trim();
            if (!jwtUtils.validateToken(token)) {
                if (isPublicPath(path, method)) {
                    // Gracefully allow public endpoints (e.g. login, refresh, mfa/verify) to proceed even with stale/expired browser tokens
                    return proceedWithoutAuth(request, exchange, chain);
                }
                return onError(exchange, "JWT token is invalid or expired", HttpStatus.UNAUTHORIZED);
            }

            try {
                String userId = jwtUtils.extractUserId(token);
                String email = jwtUtils.extractEmail(token);
                String roles = jwtUtils.extractRoles(token);
                boolean mfaVerified = jwtUtils.extractMfaVerified(token);

                // Strip client-supplied headers and set verified values from the HS512 token
                ServerHttpRequest mutatedRequest = request.mutate()
                        .headers(httpHeaders -> {
                            httpHeaders.remove(SecurityConstants.USER_ID_HEADER);
                            httpHeaders.remove(SecurityConstants.USER_EMAIL_HEADER);
                            httpHeaders.remove(SecurityConstants.USER_ROLES_HEADER);
                            httpHeaders.remove(SecurityConstants.MFA_VERIFIED_HEADER);
                        })
                        .header(SecurityConstants.USER_ID_HEADER, userId != null ? userId : "")
                        .header(SecurityConstants.USER_EMAIL_HEADER, email != null ? email : "")
                        .header(SecurityConstants.USER_ROLES_HEADER, roles != null ? roles : "")
                        .header(SecurityConstants.MFA_VERIFIED_HEADER, String.valueOf(mfaVerified))
                        .build();

                return chain.filter(exchange.mutate().request(mutatedRequest).build());
            } catch (Exception ex) {
                if (isPublicPath(path, method)) {
                    return proceedWithoutAuth(request, exchange, chain);
                }
                log.error("Failed to parse JWT token claims for path: {}", path, ex);
                return onError(exchange, "Failed to authenticate request", HttpStatus.UNAUTHORIZED);
            }
        };
    }

    private Mono<Void> proceedWithoutAuth(ServerHttpRequest request, ServerWebExchange exchange, org.springframework.cloud.gateway.filter.GatewayFilterChain chain) {
        ServerHttpRequest cleanedRequest = request.mutate()
                .headers(httpHeaders -> {
                    httpHeaders.remove(SecurityConstants.USER_ID_HEADER);
                    httpHeaders.remove(SecurityConstants.USER_EMAIL_HEADER);
                    httpHeaders.remove(SecurityConstants.USER_ROLES_HEADER);
                    httpHeaders.remove(SecurityConstants.MFA_VERIFIED_HEADER);
                })
                .build();
        return chain.filter(exchange.mutate().request(cleanedRequest).build());
    }

    private boolean isPublicPath(String path, String method) {
        if (path == null) {
            return false;
        }

        // Unauthenticated Public Auth & System Health endpoints
        if (path.equals("/api/v1/auth/login")
                || path.equals("/api/v1/auth/register")
                || path.startsWith("/api/v1/auth/register/")
                || path.equals("/api/v1/auth/verify-email")
                || path.equals("/api/v1/auth/refresh")
                || path.startsWith("/api/v1/auth/otp")
                || path.equals("/api/v1/auth/forgot-password")
                || path.equals("/api/v1/auth/reset-password")
                || path.equals("/api/v1/auth/mfa/verify")
                || path.equals("/api/v1/auth/logout")
                || path.startsWith("/actuator/")
                || path.startsWith("/fallback/")
                || path.startsWith("/ws-notify")
                || path.startsWith("/ws/simulation")
                || path.startsWith("/v3/api-docs")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/swagger-resources")
                || path.startsWith("/webjars")
                || path.equals("/api/v1/auth/token")) {
            return true;
        }

        // Read-only catalog endpoints (GET)
        if ("GET".equalsIgnoreCase(method)) {
            if (path.startsWith("/api/v1/trains")
                    || path.startsWith("/api/v1/stations")
                    || path.startsWith("/api/v1/availability")
                    || path.startsWith("/api/v1/inventory")
                    || path.startsWith("/api/v1/waitlist")
                    || path.startsWith("/api/v1/rac")
                    || path.equals("/api/v1/catalog/summary")
                    || path.startsWith("/api/v1/feedback/train/")) {
                return true;
            }

            // Public passenger experience simulation endpoints (Station board, Live ETA, Train telemetry)
            if (path.contains("/stations/") && path.endsWith("/display-board")) {
                return true;
            }
            if (path.contains("/trains/") && (path.endsWith("/eta") || path.endsWith("/stops") || path.endsWith("/delays") || path.endsWith("/live") || path.endsWith("/inventory"))) {
                return true;
            }
            if (path.contains("/coaches/") && path.endsWith("/seats")) {
                return true;
            }
            if (path.endsWith("/alerts") && path.startsWith("/api/v1/simulations/")) {
                return true;
            }
        }

        // Public AI Chat, Prediction, Provider status, Recommendations, and preauthorized booking endpoints
        if (path.equals("/api/v1/ai/chat")
                || path.equals("/api/v1/ai/providers/status")
                || path.startsWith("/api/v1/ai/predict/")
                || path.startsWith("/api/v1/ai/recommendations")
                || path.startsWith("/api/v1/recommendations")
                || path.startsWith("/api/v1/bookings")) {
            return true;
        }

        return false;
    }

    private Mono<Void> onError(ServerWebExchange exchange, String message, HttpStatus status) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        String correlationId = exchange.getRequest().getHeaders().getFirst(SecurityConstants.CORRELATION_ID_HEADER);
        byte[] bytes;
        try {
            ApiResponse<Void> apiResponse = ApiResponse.error("UNAUTHORIZED", message, correlationId);
            bytes = objectMapper.writeValueAsBytes(apiResponse);
        } catch (Throwable t) {
            String safeCorrelationId = correlationId != null ? correlationId : "";
            bytes = String.format(
                    "{\"success\":false,\"message\":\"%s\",\"error\":{\"code\":\"UNAUTHORIZED\",\"message\":\"%s\"},\"correlationId\":\"%s\"}",
                    message, message, safeCorrelationId
            ).getBytes(StandardCharsets.UTF_8);
        }

        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }

    public static class Config {
    }
}
