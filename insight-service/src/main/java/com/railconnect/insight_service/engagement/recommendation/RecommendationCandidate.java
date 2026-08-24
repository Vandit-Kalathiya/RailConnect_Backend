package com.railconnect.insight_service.engagement.recommendation;

import com.railconnect.insight_service.engagement.trigger.TriggerMatch;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * A valid option that COULD be recommended (07) - "what could we show" is answered here,
 * entirely separately from "what SHOULD we show" (ranking, below). Never persisted (10) - only
 * the winning, scored candidate becomes a durable {@code Recommendation}.
 */
public record RecommendationCandidate(
        String candidateId,
        String candidateType,
        TriggerMatch trigger,
        String userId,
        String title,
        String body,
        Map<String, Object> metadata,
        Instant generatedAt,
        Instant expiresAt) {

    public static RecommendationCandidate of(String candidateType, TriggerMatch trigger, String title, String body,
                                              Map<String, Object> metadata, Instant now, Instant expiresAt) {
        return new RecommendationCandidate(UUID.randomUUID().toString(), candidateType, trigger, trigger.userId(),
                title, body, Map.copyOf(metadata), now, expiresAt);
    }

    public boolean isExpired(Instant asOf) {
        return expiresAt != null && asOf.isAfter(expiresAt);
    }
}
