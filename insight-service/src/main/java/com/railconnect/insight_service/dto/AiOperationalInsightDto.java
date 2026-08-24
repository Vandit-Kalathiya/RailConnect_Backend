package com.railconnect.insight_service.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class AiOperationalInsightDto {

    private String summary;
    private List<String> actionableRecommendations = new ArrayList<>();
    private double networkEfficiencyScore;
    private String topBottleneckCorridor;
    private Instant generatedAt;

    public AiOperationalInsightDto() {
        this.generatedAt = Instant.now();
    }

    public AiOperationalInsightDto(String summary, List<String> actionableRecommendations,
                                  double networkEfficiencyScore, String topBottleneckCorridor) {
        this.summary = summary;
        this.actionableRecommendations = actionableRecommendations;
        this.networkEfficiencyScore = networkEfficiencyScore;
        this.topBottleneckCorridor = topBottleneckCorridor;
        this.generatedAt = Instant.now();
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public List<String> getActionableRecommendations() {
        return actionableRecommendations;
    }

    public void setActionableRecommendations(List<String> actionableRecommendations) {
        this.actionableRecommendations = actionableRecommendations;
    }

    public double getNetworkEfficiencyScore() {
        return networkEfficiencyScore;
    }

    public void setNetworkEfficiencyScore(double networkEfficiencyScore) {
        this.networkEfficiencyScore = networkEfficiencyScore;
    }

    public String getTopBottleneckCorridor() {
        return topBottleneckCorridor;
    }

    public void setTopBottleneckCorridor(String topBottleneckCorridor) {
        this.topBottleneckCorridor = topBottleneckCorridor;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public void setGeneratedAt(Instant generatedAt) {
        this.generatedAt = generatedAt;
    }
}
