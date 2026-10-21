package com.railconnect.insight_service.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiOperationalInsightDto {

    private String summary;
    @Builder.Default
    private List<String> actionableRecommendations = new ArrayList<>();
    private double networkEfficiencyScore;
    private String topBottleneckCorridor;
    @Builder.Default
    private Instant generatedAt = Instant.now();

    public AiOperationalInsightDto(String summary, List<String> actionableRecommendations,
                                  double networkEfficiencyScore, String topBottleneckCorridor) {
        this.summary = summary;
        this.actionableRecommendations = actionableRecommendations;
        this.networkEfficiencyScore = networkEfficiencyScore;
        this.topBottleneckCorridor = topBottleneckCorridor;
        this.generatedAt = Instant.now();
    }
}
