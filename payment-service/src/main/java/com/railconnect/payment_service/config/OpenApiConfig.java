package com.railconnect.payment_service.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI paymentServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("RailConnect Payment Orchestration & Refund Service API")
                        .description("Production-grade payment processing, refund orchestrator, provider adapters, and automated reconciliation")
                        .version("v2.0.0")
                        .contact(new Contact().name("RailConnect Engineering Team"))
                        .license(new License().name("Proprietary")));
    }
}
