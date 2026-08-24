package com.railconnect.insight_service.engagement.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

/**
 * Tunable weight per {@code RankingStrategy} (matched by its plain strategy name), following the
 * exact configuration shape from the documented LLD (15): {@code engagement.ranking.weights.<strategyName>=<weight>}.
 * Deliberately data, not code, so ranking behaviour can be tuned from real outcome data (09)
 * without a redeploy.
 */
@ConfigurationProperties(prefix = "engagement.ranking.weights")
public record RankingWeightsConfig(Map<String, Double> byStrategyName) {

    public RankingWeightsConfig {
        byStrategyName = byStrategyName != null ? byStrategyName : Map.of();
    }

    public double forStrategy(String name) {
        return byStrategyName.getOrDefault(name, 1.0);
    }
}
