package com.railconnect.api_gateway.controller;

import org.springdoc.webflux.ui.SwaggerWelcomeCommon;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.Map;

/**
 * Controller providing the root Swagger UI configuration endpoint and convenience redirects.
 *
 * <p>Springdoc maps its internal {@code SwaggerConfigResource} to
 * {@code ${springdoc.api-docs.path}/swagger-config}. Since {@code api-docs.path} is set to
 * {@code /v3/api-docs/gateway} for the Gateway's own specification, Swagger UI's default lookup
 * at {@code /v3/api-docs/swagger-config} must be served here to ensure the aggregated multi-service
 * dropdown and Swagger UI remote configuration load successfully.
 */
@RestController
public class SwaggerConfigController {

    private final SwaggerWelcomeCommon swaggerWelcomeCommon;

    public SwaggerConfigController(SwaggerWelcomeCommon swaggerWelcomeCommon) {
        this.swaggerWelcomeCommon = swaggerWelcomeCommon;
    }

    /**
     * Supplies the remote configuration map (including URLs of all 9 microservices) to Swagger UI.
     */
    @GetMapping(value = "/v3/api-docs/swagger-config", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<Map<String, Object>>> getSwaggerConfig(ServerHttpRequest request) {
        Map<String, Object> config = swaggerWelcomeCommon.getSwaggerUiConfig(request);
        return Mono.just(ResponseEntity.ok(config));
    }

    /**
     * User-friendly redirect for /swagger-ui and /swagger-ui/
     */
    @GetMapping(value = {"/swagger-ui", "/swagger-ui/"})
    public Mono<Void> redirectToIndex(ServerHttpResponse response) {
        response.setStatusCode(HttpStatus.FOUND);
        response.getHeaders().setLocation(URI.create("/swagger-ui/index.html"));
        return response.setComplete();
    }
}
