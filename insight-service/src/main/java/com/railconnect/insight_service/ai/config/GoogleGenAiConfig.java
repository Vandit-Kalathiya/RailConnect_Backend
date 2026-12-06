package com.railconnect.insight_service.ai.config;

import com.google.genai.Client;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * Provides a resilient {@link Client} bean for Google GenAI.
 * <p>
 * Spring AI's {@code GoogleGenAiChatAutoConfiguration} requires either an {@code api-key} or
 * Vertex AI configuration at bean creation time, throwing an {@link IllegalStateException}
 * during context refresh if credentials are blank. This configuration supplies a safe fallback
 * client when credentials are not configured, enabling the application context and hermetic
 * tests to start without error while allowing {@link com.railconnect.insight_service.ai.AiChatService}
 * to handle provider failover or graceful degradation.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(Client.class)
public class GoogleGenAiConfig {

    private static final Logger log = LoggerFactory.getLogger(GoogleGenAiConfig.class);

    @Bean
    @ConditionalOnMissingBean
    public Client googleGenAiClient(Environment environment) {
        String apiKey = environment.getProperty("spring.ai.google.genai.api-key", "");
        String projectId = environment.getProperty("spring.ai.google.genai.project-id", "");
        String location = environment.getProperty("spring.ai.google.genai.location", "");
        if (StringUtils.hasText(apiKey)) {
            String trimmedKey = apiKey.trim();
            log.info("Configuring Google GenAI Client with provided API key (length={}).", trimmedKey.length());
            return Client.builder().apiKey(trimmedKey).build();
        }
        if (StringUtils.hasText(projectId) && StringUtils.hasText(location)) {
            log.info("Configuring Google GenAI Client with Vertex AI (project: {}, location: {}).", projectId, location);
            return Client.builder().vertexAI(true).project(projectId).location(location).build();
        }
        log.warn("No Google GenAI credentials found (api-key or project-id/location). Providing placeholder client; AI features will failover or degrade gracefully.");
        return Client.builder().apiKey("disabled-placeholder-key").build();
    }
}
