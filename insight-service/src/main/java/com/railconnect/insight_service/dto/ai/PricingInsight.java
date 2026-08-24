package com.railconnect.insight_service.dto.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Spring AI structured-output target for {@code PricingPredictionService}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PricingInsight(
        @DecimalMin("0.5") @DecimalMax("3.0") double surgeMultiplier,
        @NotBlank @Pattern(regexp = "LOW|MEDIUM|HIGH|PEAK") String demandLevel,
        @NotBlank String recommendation) {
}
