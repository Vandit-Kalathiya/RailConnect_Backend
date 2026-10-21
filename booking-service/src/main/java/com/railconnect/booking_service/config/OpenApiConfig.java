package com.railconnect.booking_service.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    private static final String SECURITY_SCHEME_NAME = "BearerAuth";

    @Value("${server.port:4003}")
    private String serverPort;

    @Bean
    public OpenAPI bookingServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("RailConnect Booking & Ticket Reservation Service API")
                        .description("High-throughput PNR reservations, passenger seat hold lifecycle, RAC/Waitlist transition handling, and ticket management.")
                        .version("v1.0.0")
                        .contact(new Contact().name("RailConnect Booking Engineering").email("bookings@railconnect.com"))
                        .license(new License().name("Proprietary - RailConnect Platform")))
                .servers(List.of(
                        new Server().url("/").description("API Gateway Context (Recommended for End-to-End Testing)"),
                        new Server().url("http://localhost:" + serverPort).description("Direct Microservice Context (Local Standalone)")
                ))
                .components(new Components()
                        .addSecuritySchemes(SECURITY_SCHEME_NAME, new SecurityScheme()
                                .name(SECURITY_SCHEME_NAME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Enter your Bearer JWT token obtained from POST /api/v1/auth/login or /api/v1/auth/token.")))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME));
    }
}
