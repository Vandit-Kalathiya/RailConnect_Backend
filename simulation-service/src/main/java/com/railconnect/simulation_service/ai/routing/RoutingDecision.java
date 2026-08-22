package com.railconnect.simulation_service.ai.routing;

import com.railconnect.simulation_service.ai.copilot.AIDispatchRecommendation;

public record RoutingDecision(
        boolean autoExecuted,
        String executionMode, // "AUTOPILOT" or "MANUAL_REVIEW"
        AIDispatchRecommendation recommendation,
        String routingRationale
) {
    public static RoutingDecision autopilot(AIDispatchRecommendation recommendation, String rationale) {
        return new RoutingDecision(true, "AUTOPILOT", recommendation, rationale);
    }

    public static RoutingDecision manualReview(AIDispatchRecommendation recommendation, String rationale) {
        return new RoutingDecision(false, "MANUAL_REVIEW", recommendation, rationale);
    }
}
