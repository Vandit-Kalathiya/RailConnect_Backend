package com.railconnect.api_gateway;

import org.junit.jupiter.api.Test;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springdoc.core.providers.SpringWebProvider;
import org.springdoc.webflux.ui.SwaggerConfigResource;
import org.springdoc.webflux.ui.SwaggerWelcomeWebFlux;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpResponse;
import reactor.test.StepVerifier;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SwaggerUiTest {

    @Test
    void testSwaggerWelcomeRedirectsWithoutNoSuchMethodError() {
        SwaggerUiConfigProperties swaggerUiConfig = new SwaggerUiConfigProperties();
        SpringDocConfigProperties springDocConfig = new SpringDocConfigProperties();
        SpringWebProvider springWebProvider = org.mockito.Mockito.mock(SpringWebProvider.class);
        org.mockito.Mockito.when(springWebProvider.findPathPrefix(org.mockito.ArgumentMatchers.any())).thenReturn("");

        SwaggerWelcomeWebFlux welcomeWebFlux = new SwaggerWelcomeWebFlux(swaggerUiConfig, springDocConfig, springWebProvider);

        MockServerHttpRequest request = MockServerHttpRequest.get("http://localhost:4000/swagger-ui.html").build();
        MockServerHttpResponse response = new MockServerHttpResponse();

        // Must complete without NoSuchMethodError from UriComponentsBuilder.fromHttpRequest
        StepVerifier.create(welcomeWebFlux.redirectToUi(request, response))
                .verifyComplete();

        assertEquals(HttpStatus.FOUND, response.getStatusCode());
        assertTrue(response.getHeaders().getLocation().toString().contains("index.html"));
    }

    @Test
    void testSwaggerConfigResourceGeneratesConfigWithoutError() {
        SwaggerUiConfigProperties swaggerUiConfig = new SwaggerUiConfigProperties();
        swaggerUiConfig.setConfigUrl("/v3/api-docs/swagger-config");
        SpringDocConfigProperties springDocConfig = new SpringDocConfigProperties();
        SpringWebProvider springWebProvider = org.mockito.Mockito.mock(SpringWebProvider.class);

        SwaggerWelcomeWebFlux welcomeWebFlux = new SwaggerWelcomeWebFlux(swaggerUiConfig, springDocConfig, springWebProvider);
        SwaggerConfigResource configResource = new SwaggerConfigResource(welcomeWebFlux);

        MockServerHttpRequest request = MockServerHttpRequest.get("http://localhost:4000/v3/api-docs/swagger-config").build();
        Map<String, Object> config = configResource.getSwaggerUiConfig(request);

        assertNotNull(config);
        assertNotNull(config.get("configUrl"));
    }

    @Test
    void testSwaggerConfigControllerReturnsConfigMap() {
        SwaggerUiConfigProperties swaggerUiConfig = new SwaggerUiConfigProperties();
        swaggerUiConfig.setConfigUrl("/v3/api-docs/swagger-config");
        SpringDocConfigProperties springDocConfig = new SpringDocConfigProperties();
        SpringWebProvider springWebProvider = org.mockito.Mockito.mock(SpringWebProvider.class);

        SwaggerWelcomeWebFlux welcomeWebFlux = new SwaggerWelcomeWebFlux(swaggerUiConfig, springDocConfig, springWebProvider);
        com.railconnect.api_gateway.controller.SwaggerConfigController controller =
                new com.railconnect.api_gateway.controller.SwaggerConfigController(welcomeWebFlux);

        MockServerHttpRequest request = MockServerHttpRequest.get("http://localhost:4000/v3/api-docs/swagger-config").build();
        StepVerifier.create(controller.getSwaggerConfig(request))
                .assertNext(response -> {
                    assertEquals(HttpStatus.OK, response.getStatusCode());
                    assertNotNull(response.getBody());
                    assertEquals("/v3/api-docs/swagger-config", response.getBody().get("configUrl"));
                })
                .verifyComplete();
    }

    @Test
    void testSwaggerConfigControllerRedirectsSwaggerUi() {
        SwaggerUiConfigProperties swaggerUiConfig = new SwaggerUiConfigProperties();
        SpringDocConfigProperties springDocConfig = new SpringDocConfigProperties();
        SpringWebProvider springWebProvider = org.mockito.Mockito.mock(SpringWebProvider.class);

        SwaggerWelcomeWebFlux welcomeWebFlux = new SwaggerWelcomeWebFlux(swaggerUiConfig, springDocConfig, springWebProvider);
        com.railconnect.api_gateway.controller.SwaggerConfigController controller =
                new com.railconnect.api_gateway.controller.SwaggerConfigController(welcomeWebFlux);

        MockServerHttpResponse response = new MockServerHttpResponse();
        StepVerifier.create(controller.redirectToIndex(response))
                .verifyComplete();

        assertEquals(HttpStatus.FOUND, response.getStatusCode());
        assertEquals("/swagger-ui/index.html", response.getHeaders().getLocation().toString());
    }
}
