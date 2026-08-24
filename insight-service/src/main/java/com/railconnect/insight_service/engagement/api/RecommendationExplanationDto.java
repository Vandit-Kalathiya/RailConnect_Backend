package com.railconnect.insight_service.engagement.api;

import java.util.Map;

/** The full "why am I seeing this" (11) - doubles as the internal audit/support view (12). */
public record RecommendationExplanationDto(String recommendationId, String triggerType, String reason,
                                            double score, Map<String, Double> scoreBreakdown, Map<String, Object> triggerContext) {
}
