package com.railconnect.insight_service.engagement.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Registers the {@code record}-based {@link RankingWeightsConfig} configuration properties
 * (records aren't auto-registered like {@code @Component}-annotated classes) and provides the
 * single {@link Clock} bean used everywhere in the engagement module instead of scattered
 * {@code Instant.now()} calls, so trigger/ranking/frequency-cap logic stays deterministically
 * testable (see {@code insight-service} testing guidance).
 */
@Configuration
@EnableConfigurationProperties(RankingWeightsConfig.class)
public class EngagementModuleConfig {

    @Bean
    public Clock engagementClock() {
        return Clock.systemUTC();
    }
}
