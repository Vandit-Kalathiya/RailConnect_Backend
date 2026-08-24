package com.railconnect.insight_service.dto.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** Spring AI structured-output target for {@code RecommendationService}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RecommendationResponse(@NotEmpty @Valid List<TrainRecommendation> recommendations) {
}
