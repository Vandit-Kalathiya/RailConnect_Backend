package com.railconnect.insight_service.dto.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** Spring AI structured-output target for {@code AnalyticsService} operational/strategic insights. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OperationalInsight(
        @NotBlank String summary,
        @NotEmpty List<String> actionableRecommendations,
        @DecimalMin("0.0") @DecimalMax("1.0") double networkEfficiencyScore,
        @NotBlank String topBottleneckCorridor) {
}
