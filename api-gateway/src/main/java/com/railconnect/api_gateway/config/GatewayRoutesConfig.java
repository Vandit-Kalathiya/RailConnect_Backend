package com.railconnect.api_gateway.config;

import com.railconnect.api_gateway.filter.AuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayRoutesConfig {

    private final AuthenticationFilter authenticationFilter;

    @Value("${USER_SERVICE_URL:http://localhost:4001}")
    private String userServiceUrl;

    @Value("${TRAIN_CATALOG_SERVICE_URL:http://localhost:4002}")
    private String trainCatalogServiceUrl;

    @Value("${BOOKING_SERVICE_URL:http://localhost:4003}")
    private String bookingServiceUrl;

    @Value("${PAYMENT_SERVICE_URL:http://localhost:4004}")
    private String paymentServiceUrl;

    @Value("${NOTIFICATION_SERVICE_URL:http://localhost:4005}")
    private String notificationServiceUrl;

    @Value("${FEEDBACK_SERVICE_URL:http://localhost:4006}")
    private String feedbackServiceUrl;

    @Value("${INSIGHT_SERVICE_URL:http://localhost:4007}")
    private String insightServiceUrl;

    @Value("${SIMULATION_SERVICE_URL:http://localhost:4008}")
    private String simulationServiceUrl;

    public GatewayRoutesConfig(AuthenticationFilter authenticationFilter) {
        this.authenticationFilter = authenticationFilter;
    }

    @Bean
    public RouteLocator customRouteLocator(RouteLocatorBuilder builder) {
        return builder.routes()
                // Auth endpoints (User Service)
                .route("auth-route", r -> r
                        .path("/api/v1/auth/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(userServiceUrl))

                // User & Role Management (User Service) - Protected
                .route("user-service-route", r -> r
                        .path("/api/v1/users/**", "/api/v1/roles/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(userServiceUrl))

                // Train Catalog Service - Public / Read & Admin Mutations
                .route("train-catalog-service-route", r -> r
                        .path("/api/v1/trains/**", "/api/v1/trains",
                              "/api/v1/stations/**", "/api/v1/stations",
                              "/api/v1/availability/**", "/api/v1/availability",
                              "/api/v1/inventory/**", "/api/v1/inventory",
                              "/api/v1/waitlist/**", "/api/v1/waitlist",
                              "/api/v1/rac/**", "/api/v1/rac",
                              "/api/v1/catalog/**", "/api/v1/catalog")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(trainCatalogServiceUrl))

                // Train Catalog Service - Seat Allocation Engine - Protected
                .route("seat-allocation-route", r -> r
                        .path("/api/v1/seat-allocations/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(trainCatalogServiceUrl))

                // Booking Service - Protected
                .route("booking-service-route", r -> r
                        .path("/api/v1/bookings/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(bookingServiceUrl))

                // Payment Service - Protected
                .route("payment-service-route", r -> r
                        .path("/api/v1/payments/**", "/api/v1/payments", "/api/v1/webhooks/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(paymentServiceUrl))

                // Notification Service - Protected REST API
                .route("notification-service-route", r -> r
                        .path("/api/v1/notifications/**")
                        .filters(f -> f
                                .filter(authenticationFilter.apply(new AuthenticationFilter.Config()))
                                // Deduplicate any CORS headers added by the downstream service
                                .dedupeResponseHeader("Access-Control-Allow-Origin Access-Control-Allow-Credentials", "RETAIN_FIRST"))
                        .uri(notificationServiceUrl))

                // Notification Service - Real-Time WebSocket & STOMP Broker
                // Strips inbound Origin so downstream WebSocket does not conflict with gateway CORS,
                // and dedupes CORS response headers so SockJS HTTP handshakes survive cleanly.
                .route("notification-websocket-route", r -> r
                        .path("/ws-notify/**", "/ws-notify")
                        .filters(f -> f
                                .removeRequestHeader("Origin")
                                .dedupeResponseHeader("Access-Control-Allow-Origin Access-Control-Allow-Credentials", "RETAIN_FIRST"))
                        .uri(notificationServiceUrl))

                // Feedback Service - Protected
                .route("feedback-service-route", r -> r
                        .path("/api/v1/feedback/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(feedbackServiceUrl))

                // Insight / AI & Recommendations Service
                .route("insight-service-route", r -> r
                        .path("/api/v1/ai/**", "/api/v1/recommendations/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(insightServiceUrl))

                // Owner-scoped passenger preferences: notification topics/channels/quiet hours and
                // the accessibility profile. These live in insight-service and are reached by the
                // authenticated caller's own id, never by a user id in the path.
                .route("insight-preferences-route", r -> r
                        .path("/api/v1/me/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(insightServiceUrl))

                // Simulation Service - Operations & Passenger Experience
                .route("simulation-service-route", r -> r
                        .path("/api/v1/simulations/**", "/api/v1/simulation/**", "/api/v1/dispatch/**",
                              "/api/v1/copilot/**", "/api/v1/analytics/**", "/api/v1/passenger/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(simulationServiceUrl))

                // Simulation Service - Real-Time WebSocket & Telemetry Broker
                // Same pattern: strip Origin so simulation-service WebSocket doesn't double-set CORS
                .route("simulation-websocket-route", r -> r
                        .path("/ws/simulation/**", "/ws/simulation")
                        .filters(f -> f
                                .removeRequestHeader("Origin")
                                .dedupeResponseHeader("Access-Control-Allow-Origin Access-Control-Allow-Credentials", "RETAIN_FIRST"))
                        .uri(simulationServiceUrl))

                // ==========================================
                // OpenAPI / Swagger Documentation Endpoints
                // ==========================================
                .route("user-service-docs", r -> r
                        .path("/v3/api-docs/user-service/**", "/v3/api-docs/user-service")
                        .filters(f -> f.rewritePath("/v3/api-docs/user-service(?<segment>.*)", "/v3/api-docs${segment}"))
                        .uri(userServiceUrl))

                .route("train-catalog-service-docs", r -> r
                        .path("/v3/api-docs/train-catalog-service/**", "/v3/api-docs/train-catalog-service")
                        .filters(f -> f.rewritePath("/v3/api-docs/train-catalog-service(?<segment>.*)", "/v3/api-docs${segment}"))
                        .uri(trainCatalogServiceUrl))

                .route("booking-service-docs", r -> r
                        .path("/v3/api-docs/booking-service/**", "/v3/api-docs/booking-service")
                        .filters(f -> f.rewritePath("/v3/api-docs/booking-service(?<segment>.*)", "/v3/api-docs${segment}"))
                        .uri(bookingServiceUrl))

                .route("payment-service-docs", r -> r
                        .path("/v3/api-docs/payment-service/**", "/v3/api-docs/payment-service")
                        .filters(f -> f.rewritePath("/v3/api-docs/payment-service(?<segment>.*)", "/v3/api-docs${segment}"))
                        .uri(paymentServiceUrl))

                .route("notification-service-docs", r -> r
                        .path("/v3/api-docs/notification-service/**", "/v3/api-docs/notification-service")
                        .filters(f -> f.rewritePath("/v3/api-docs/notification-service(?<segment>.*)", "/v3/api-docs${segment}"))
                        .uri(notificationServiceUrl))

                .route("feedback-service-docs", r -> r
                        .path("/v3/api-docs/feedback-service/**", "/v3/api-docs/feedback-service")
                        .filters(f -> f.rewritePath("/v3/api-docs/feedback-service(?<segment>.*)", "/v3/api-docs${segment}"))
                        .uri(feedbackServiceUrl))

                .route("insight-service-docs", r -> r
                        .path("/v3/api-docs/insight-service/**", "/v3/api-docs/insight-service")
                        .filters(f -> f.rewritePath("/v3/api-docs/insight-service(?<segment>.*)", "/v3/api-docs${segment}"))
                        .uri(insightServiceUrl))

                .route("simulation-service-docs", r -> r
                        .path("/v3/api-docs/simulation-service/**", "/v3/api-docs/simulation-service")
                        .filters(f -> f.rewritePath("/v3/api-docs/simulation-service(?<segment>.*)", "/v3/api-docs${segment}"))
                        .uri(simulationServiceUrl))

                .build();
    }
}
