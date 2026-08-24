package com.railconnect.insight_service.engagement.api;

import com.railconnect.insight_service.engagement.persistence.RecommendationEntity;

import java.time.Instant;

/** In-app recommendation feed item (11) - deliberately exposes only what the frontend needs, not internal implementation detail. */
public record RecommendationCardDto(String id, String category, String title, String body, String reason, Instant createdAt) {

    public static RecommendationCardDto from(RecommendationEntity entity, String reason) {
        return new RecommendationCardDto(entity.getId(), entity.getCategory().name(), entity.getTitle(), entity.getBody(),
                reason, entity.getCreatedAt());
    }
}
