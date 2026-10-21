package org.springdoc.webflux.ui;

import java.net.URI;
import java.util.Map;
import java.util.Objects;

import org.apache.commons.lang3.StringUtils;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.core.properties.SwaggerUiConfigParameters;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springdoc.ui.AbstractSwaggerWelcome;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

/**
 * Spring Framework 7 / Spring Boot 4 compatibility shim for Springdoc WebFlux UI.
 *
 * <p>In Spring Framework 7, {@code UriComponentsBuilder.fromHttpRequest(HttpRequest)} was removed.
 * Springdoc 2.x references this method descriptor in {@code buildFromCurrentContextPath}, which causes
 * a runtime {@link NoSuchMethodError}.
 *
 * <p>This source-level shim overrides the Springdoc class directly using {@link UriComponentsBuilder#fromUri(URI)},
 * providing complete binary and source compatibility for Spring Framework 7.
 */
public abstract class SwaggerWelcomeCommon extends AbstractSwaggerWelcome {

    protected SwaggerWelcomeCommon(SwaggerUiConfigProperties swaggerUiConfig, SpringDocConfigProperties springDocConfigProperties) {
        super(swaggerUiConfig, springDocConfigProperties);
    }

    protected Mono<Void> redirectToUi(ServerHttpRequest request, ServerHttpResponse response) {
        SwaggerUiConfigParameters swaggerUiConfigParameters = new SwaggerUiConfigParameters(swaggerUiConfig);
        buildFromCurrentContextPath(swaggerUiConfigParameters, request);
        String prefix = springDocConfigProperties.getWebjars().getPrefix();
        String webjarsPrefix = "/webjars".equals(prefix) ? "" : prefix;
        String uiRoot = swaggerUiConfigParameters.getContextPath() + swaggerUiConfigParameters.getUiRootPath() + webjarsPrefix + getSwaggerUiUrl();
        UriComponentsBuilder uriBuilder = getUriComponentsBuilder(swaggerUiConfigParameters, uiRoot);
        request.getQueryParams().forEach((key, values) -> {
            for (String val : values) {
                uriBuilder.queryParam(key, val);
            }
        });
        response.setStatusCode(HttpStatus.FOUND);
        response.getHeaders().setLocation(URI.create(uriBuilder.build().encode().toString()));
        return response.setComplete();
    }

    protected void calculateOauth2RedirectUrl(SwaggerUiConfigParameters swaggerUiConfigParameters, UriComponentsBuilder uriComponentsBuilder) {
        if (StringUtils.isBlank(swaggerUiConfig.getOauth2RedirectUrl()) || !swaggerUiConfigParameters.isValidUrl(swaggerUiConfig.getOauth2RedirectUrl())) {
            String prefix = springDocConfigProperties.getWebjars().getPrefix();
            String webjarsPrefix = "/webjars".equals(prefix) ? "" : prefix;
            swaggerUiConfigParameters.setOauth2RedirectUrl(
                uriComponentsBuilder
                    .path(swaggerUiConfigParameters.getUiRootPath())
                    .path(webjarsPrefix)
                    .path(getOauth2RedirectUrl())
                    .build()
                    .toString()
            );
        }
    }

    public Map<String, Object> getSwaggerUiConfig(ServerHttpRequest request) {
        SwaggerUiConfigParameters swaggerUiConfigParameters = new SwaggerUiConfigParameters(swaggerUiConfig);
        buildFromCurrentContextPath(swaggerUiConfigParameters, request);
        return swaggerUiConfigParameters.getConfigParameters();
    }

    void buildFromCurrentContextPath(SwaggerUiConfigParameters swaggerUiConfigParameters, ServerHttpRequest request) {
        init(swaggerUiConfigParameters);
        swaggerUiConfigParameters.setContextPath(request.getPath().contextPath().value());
        // Use fromUri(request.getURI()) which is fully supported in Spring Framework 7
        String uri = UriComponentsBuilder.fromUri(request.getURI()).toUriString();
        String contextPath = UriComponentsBuilder.fromPath(request.getPath().contextPath().value()).toUriString();
        int index = uri.indexOf(contextPath) + contextPath.length();
        if (index > 0) {
            uri = uri.substring(0, index);
        } else {
            uri = uri.replace(request.getPath().toString(), "");
        }
        buildConfigUrl(swaggerUiConfigParameters, UriComponentsBuilder.fromUriString(uri));
    }
}
