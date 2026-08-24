package com.railconnect.insight_service.engagement.recommendation;

import java.util.Map;

record ScoredRecommendation(RecommendationCandidate candidate, double score, Map<String, Double> breakdown) {
}
