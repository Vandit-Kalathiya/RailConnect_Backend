package com.railconnect.insight_service.dto.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;

/** A single AI-ranked train recommendation, grounded in real catalog data supplied as prompt context. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TrainRecommendation(
        @NotBlank String trainId,
        @NotBlank String trainNumber,
        @NotBlank String trainName,
        @NotBlank String origin,
        @NotBlank String destination,
        @DecimalMin("0.0") @DecimalMax("1.0") double matchScore,
        @NotBlank String reason) {
}
