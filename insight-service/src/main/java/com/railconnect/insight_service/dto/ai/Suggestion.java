package com.railconnect.insight_service.dto.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Spring AI structured-output target for a single proactively generated, event-triggered
 * suggestion (as opposed to {@link RecommendationResponse}, which ranks multiple trains for a
 * user-initiated request).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Suggestion(
        @NotBlank String title,
        @NotBlank String message,
        @NotBlank @Pattern(regexp = "TRAVEL|PRICING|DELAY|BOOKING|STATION") String category,
        @NotBlank @Pattern(regexp = "INFO|SUCCESS|WARNING|CRITICAL") String severity) {
}
