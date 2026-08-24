package com.railconnect.insight_service.dto.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Spring AI structured-output target for {@code DelayPredictionService}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DelayPrediction(
        @Min(0) int estimatedDelayMinutes,
        @NotBlank @Pattern(regexp = "LOW|MEDIUM|HIGH|CRITICAL") String delayRisk,
        @DecimalMin("0.0") @DecimalMax("1.0") double onTimeProbability,
        @NotBlank String explanation) {
}
