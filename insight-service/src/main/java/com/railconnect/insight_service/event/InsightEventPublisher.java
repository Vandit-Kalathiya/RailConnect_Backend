package com.railconnect.insight_service.event;

import com.railconnect.common.event.insight.InsightEventPayload;

public interface InsightEventPublisher {

    void publishRecommendationGenerated(String userId, InsightEventPayload payload);

    void publishDelayAlert(String trainNumber, InsightEventPayload payload);

    void publishSurgePriceAlert(String trainNumber, InsightEventPayload payload);

    void publishTransitInsight(String aggregateId, InsightEventPayload payload);
}
