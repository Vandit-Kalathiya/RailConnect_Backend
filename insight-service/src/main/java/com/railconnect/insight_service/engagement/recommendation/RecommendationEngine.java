package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.engagement.config.EngagementProperties;
import com.railconnect.insight_service.engagement.config.RankingWeightsConfig;
import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Two-stage recommendation generation (07): candidate generation ("what could we show") is
 * completely separate from ranking ("what should we show"). Ranking is deterministic weighted
 * scoring - no AI/LLM anywhere in this decision path (22, success criteria 16), so it stays
 * explainable, reproducible, and testable.
 */
@Component
public class RecommendationEngine {

    private final List<CandidateGenerator> candidateGenerators;
    private final List<RankingStrategy> rankingStrategies;
    private final RankingWeightsConfig weights;
    private final EngagementProperties properties;

    public RecommendationEngine(List<CandidateGenerator> candidateGenerators,
                                 List<RankingStrategy> rankingStrategies,
                                 RankingWeightsConfig weights,
                                 EngagementProperties properties) {
        this.candidateGenerators = candidateGenerators;
        this.rankingStrategies = rankingStrategies;
        this.weights = weights;
        this.properties = properties;
    }

    public RankedRecommendation generate(TriggerMatch match) {
        List<RecommendationCandidate> candidates = candidateGenerators.stream()
                .filter(g -> g.supports(match.triggerType()))
                .flatMap(g -> g.generate(match).stream())
                .toList();

        if (candidates.isEmpty()) {
            return RankedRecommendation.none(match);
        }
        if (!properties.isRankingEnabled()) {
            RecommendationCandidate first = candidates.get(0);
            return new RankedRecommendation(match, first, 1.0, Map.of());
        }

        return candidates.stream()
                .map(c -> score(c, match))
                .max(Comparator.comparingDouble(ScoredRecommendation::score))
                .map(sr -> new RankedRecommendation(match, sr.candidate(), sr.score(), sr.breakdown()))
                .orElse(RankedRecommendation.none(match));
    }

    private ScoredRecommendation score(RecommendationCandidate candidate, TriggerMatch match) {
        Map<String, Double> breakdown = new HashMap<>();
        double total = 0.0;
        for (RankingStrategy strategy : rankingStrategies) {
            double componentScore = strategy.score(candidate, match);
            double weight = weights.forStrategy(strategy.name());
            breakdown.put(strategy.name(), componentScore);
            total += componentScore * weight;
        }
        return new ScoredRecommendation(candidate, total, breakdown);
    }
}
