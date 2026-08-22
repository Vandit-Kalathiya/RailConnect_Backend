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
            if (org.springframework.http.HttpMethod.OPTIONS.equals(request.getMethod())) {
                return chain.filter(exchange);
            }

            String path = request.getURI().getPath();

            // Public allowlist paths
            if (isPublicPath(path)) {
                // Strip any client-supplied identity headers even on public paths to prevent injection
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

            String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            if (authHeader == null || authHeader.isBlank()) {
                return onError(exchange, "Authorization header is missing", HttpStatus.UNAUTHORIZED);
            }

            if (!authHeader.startsWith("Bearer ")) {
                return onError(exchange, "Invalid Authorization header format. Expected 'Bearer <token>'", HttpStatus.UNAUTHORIZED);
            }

            String token = authHeader.substring(7).trim();
            if (!jwtUtils.validateToken(token)) {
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
                log.error("Failed to parse JWT token claims for path: {}", path, ex);
                return onError(exchange, "Failed to authenticate request", HttpStatus.UNAUTHORIZED);
            }
        };
    }

    private boolean isPublicPath(String path) {
        if (path == null) {
            return false;
        }
        return path.startsWith("/api/v1/auth/")
                || path.startsWith("/actuator/")
                || path.startsWith("/fallback/")
                || path.equals("/api/v1/auth/login")
                || path.equals("/api/v1/auth/register")
                || path.equals("/api/v1/auth/verify-email")
                || path.equals("/api/v1/auth/refresh")
                || path.equals("/api/v1/auth/otp/request")
                || path.equals("/api/v1/auth/otp/verify")
                || path.equals("/api/v1/auth/forgot-password")
                || path.equals("/api/v1/auth/reset-password")
                || path.equals("/api/v1/auth/mfa/verify");
    }

    private Mono<Void> onError(ServerWebExchange exchange, String message, HttpStatus status) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        String correlationId = exchange.getRequest().getHeaders().getFirst(SecurityConstants.CORRELATION_ID_HEADER);
        ApiResponse<Void> apiResponse = ApiResponse.error("UNAUTHORIZED", message, correlationId);

        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(apiResponse);
        } catch (JsonProcessingException e) {
            bytes = ("{\"success\":false,\"error\":{\"code\":\"UNAUTHORIZED\",\"message\":\"" + message + "\"}}").getBytes(StandardCharsets.UTF_8);
        }

        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }

    public static class Config {
    }
}
