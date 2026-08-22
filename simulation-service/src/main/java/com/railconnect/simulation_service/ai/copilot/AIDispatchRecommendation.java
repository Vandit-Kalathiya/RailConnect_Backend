package com.railconnect.simulation_service.ai.copilot;

import com.railconnect.simulation_service.dispatch.DispatchActionType;

import java.util.List;
import java.util.UUID;

public record AIDispatchRecommendation(
        UUID recommendationId,
        DispatchActionType recommendedAction,
        UUID targetTrainId,
        String targetTrainNumber,
        String rationale,
        double confidenceScore,
        List<String> tradeOffs,
        List<String> precedentCitations,
        Integer suggestedHoldDurationSeconds,
        UUID suggestedPlatformId
) {}
