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

    public GatewayRoutesConfig(AuthenticationFilter authenticationFilter) {
        this.authenticationFilter = authenticationFilter;
    }

    @Bean
    public RouteLocator customRouteLocator(RouteLocatorBuilder builder) {
        return builder.routes()
                // Auth endpoints (User Service) - Public
                .route("auth-route", r -> r
                        .path("/api/v1/auth/**")
                        .uri(userServiceUrl))

                // User Management (User Service) - Protected
                .route("user-service-route", r -> r
                        .path("/api/v1/users/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(userServiceUrl))

                // Train Catalog Service - Public / Read
                .route("train-catalog-service-route", r -> r
                        .path("/api/v1/trains/**", "/api/v1/stations/**", "/api/v1/availability/**",
                              "/api/v1/inventory/**", "/api/v1/waitlist/**", "/api/v1/rac/**")
                        .uri(trainCatalogServiceUrl))

                // Booking Service - Protected
                .route("booking-service-route", r -> r
                        .path("/api/v1/bookings/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(bookingServiceUrl))

                // Payment Service - Protected
                .route("payment-service-route", r -> r
                        .path("/api/v1/payments/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(paymentServiceUrl))

                // Notification Service - Protected REST API
                .route("notification-service-route", r -> r
                        .path("/api/v1/notifications/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(notificationServiceUrl))

                // Notification Service - Real-Time WebSocket & STOMP Broker
                .route("notification-websocket-route", r -> r
                        .path("/ws-notify/**", "/ws-notify")
                        .uri(notificationServiceUrl))

                // Feedback Service - Protected
                .route("feedback-service-route", r -> r
                        .path("/api/v1/feedback/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(feedbackServiceUrl))

                // Insight / AI Service - Protected
                .route("insight-service-route", r -> r
                        .path("/api/v1/ai/**")
                        .filters(f -> f.filter(authenticationFilter.apply(new AuthenticationFilter.Config())))
                        .uri(insightServiceUrl))

                .build();
    }
}
