package com.railconnect.api_gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
public class CorsConfig {

    // Comma-separated list of allowed frontend origins. No wildcard (*) because
    // allowCredentials=true requires concrete origins per the CORS spec. Setting
    // both causes browsers to reject responses with the duplicate-value error.
    @Value("${CORS_ALLOWED_ORIGINS:http://localhost:5173,http://localhost:3000,http://127.0.0.1:5173,http://127.0.0.1:3000}")
    private String corsAllowedOrigins;

    @Bean
    public CorsWebFilter corsWebFilter() {
        CorsConfiguration corsConfig = new CorsConfiguration();
        corsConfig.setAllowedOrigins(Arrays.asList(corsAllowedOrigins.split(",")));
        corsConfig.setMaxAge(3600L);
        corsConfig.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH", "HEAD"));
        corsConfig.setAllowedHeaders(List.of("*"));
        corsConfig.setExposedHeaders(Arrays.asList(
                HttpHeaders.AUTHORIZATION,
                "Content-Type",
                "X-Correlation-Id",
                "X-User-Id",
                "X-User-Roles",
                "X-User-Email"
        ));
        corsConfig.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfig);

        // WebSocket upgrade handshakes are exempt from CORS: the browser does not evaluate
        // Access-Control-* headers on a 101 Switching Protocols response, and echoing
        // Allow-Credentials onto an upgrade is invalid. Registering a null configuration for
        // the WebSocket paths disables the filter there so the handshake response stays clean.
        source.registerCorsConfiguration("/ws-notify/**", null);
        source.registerCorsConfiguration("/ws/simulation/**", null);

        return new CorsWebFilter(source);
    }
}
