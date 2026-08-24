package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.engagement.config.EngagementProperties;
import com.railconnect.insight_service.engagement.config.RankingWeightsConfig;
import com.railconnect.insight_service.engagement.trigger.Severity;
import com.railconnect.insight_service.engagement.trigger.TriggerMatch;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecommendationEngineTest {

    private static TriggerMatch match(Severity severity) {
        return TriggerMatch.of(TriggerType.DELAY_IMPACT, severity, "evt-1", "user-1", Instant.now(), Map.of("trainNumber", "12951"));
    }

    private static RecommendationCandidate candidate(String type, TriggerMatch match) {
        return RecommendationCandidate.of(type, match, "title", "body", Map.of(), Instant.now(), null);
    }

    @Test
    void picksHighestScoringCandidate_deterministically() {
        TriggerMatch triggerMatch = match(Severity.TIME_SENSITIVE);
        RecommendationCandidate informational = candidate("delay_notice", triggerMatch);
        RecommendationCandidate actionable = candidate("alternate_train", triggerMatch);

        RecommendationEngine engine = new RecommendationEngine(
                List.of(new StubCandidateGenerator(t -> t == TriggerType.DELAY_IMPACT, informational, actionable)),
                List.of(new RelevanceRankingStrategy(), new UrgencyRankingStrategy()),
                new RankingWeightsConfig(Map.of()),
                enabledProperties());

        // Run multiple times to prove determinism (85: ranking must be reproducible).
        for (int i = 0; i < 5; i++) {
            RankedRecommendation result = engine.generate(triggerMatch);
            assertEquals("alternate_train", result.candidate().candidateType());
        }
    }

    @Test
    void returnsNone_whenNoCandidatesGenerated() {
        RecommendationEngine engine = new RecommendationEngine(
                List.of(), List.of(new RelevanceRankingStrategy()), new RankingWeightsConfig(Map.of()), enabledProperties());
        RankedRecommendation result = engine.generate(match(Severity.STANDARD));
        assertTrue(result.isEmpty());
    }

    @Test
    void rankingDisabled_usesFirstCandidate() {
        TriggerMatch triggerMatch = match(Severity.STANDARD);
        RecommendationCandidate first = candidate("delay_notice", triggerMatch);
        RecommendationCandidate second = candidate("alternate_train", triggerMatch);

        EngagementProperties properties = enabledProperties();
        properties.setRankingEnabled(false);

        RecommendationEngine engine = new RecommendationEngine(
                List.of(new StubCandidateGenerator(t -> t == TriggerType.DELAY_IMPACT, first, second)),
                List.of(new RelevanceRankingStrategy()), new RankingWeightsConfig(Map.of()), properties);

        RankedRecommendation result = engine.generate(triggerMatch);
        assertEquals("delay_notice", result.candidate().candidateType());
    }

    private static EngagementProperties enabledProperties() {
        return new EngagementProperties();
    }

    /** Minimal inline candidate generator for the two-candidate test fixture. */
    private record StubCandidateGenerator(java.util.function.Predicate<TriggerType> supportsPredicate,
                                           RecommendationCandidate... candidates) implements CandidateGenerator {
        @Override
        public boolean supports(TriggerType type) {
            return supportsPredicate.test(type);
        }

        @Override
        public List<RecommendationCandidate> generate(TriggerMatch match) {
            return List.of(candidates);
        }
    }
}
