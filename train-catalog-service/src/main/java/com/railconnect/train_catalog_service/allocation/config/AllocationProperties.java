package com.railconnect.train_catalog_service.allocation.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "railconnect.allocation")
public class AllocationProperties {

    private int maxPassengersPerBooking = 6;
    private int candidateLimit = 50;
    private int maxRetryAttempts = 3;
    private long holdTtlSeconds = 300;
    private int mediumBandIterationCap = 10;
    private long bandThreeTimeBudgetMs = 50;
    private long optimizerTimeoutMs = 200;
    private int minUsefulRunLength = 2;
    private double fragmentPenaltyWeight = 100.0;
    private double contiguityBonusWeight = 50.0;
    private double scarcityPreservationPenalty = 120.0;

    private ScoringWeightsConfig weights = new ScoringWeightsConfig();
    private AllocationFeatureFlags features = new AllocationFeatureFlags();

    public int getMaxPassengersPerBooking() {
        return maxPassengersPerBooking;
    }

    public void setMaxPassengersPerBooking(int maxPassengersPerBooking) {
        this.maxPassengersPerBooking = maxPassengersPerBooking;
    }

    public int getCandidateLimit() {
        return candidateLimit;
    }

    public void setCandidateLimit(int candidateLimit) {
        this.candidateLimit = candidateLimit;
    }

    public int getMaxRetryAttempts() {
        return maxRetryAttempts;
    }

    public void setMaxRetryAttempts(int maxRetryAttempts) {
        this.maxRetryAttempts = maxRetryAttempts;
    }

    public long getHoldTtlSeconds() {
        return holdTtlSeconds;
    }

    public void setHoldTtlSeconds(long holdTtlSeconds) {
        this.holdTtlSeconds = holdTtlSeconds;
    }

    public int getMediumBandIterationCap() {
        return mediumBandIterationCap;
    }

    public void setMediumBandIterationCap(int mediumBandIterationCap) {
        this.mediumBandIterationCap = mediumBandIterationCap;
    }

    public long getBandThreeTimeBudgetMs() {
        return bandThreeTimeBudgetMs;
    }

    public void setBandThreeTimeBudgetMs(long bandThreeTimeBudgetMs) {
        this.bandThreeTimeBudgetMs = bandThreeTimeBudgetMs;
    }

    public long getOptimizerTimeoutMs() {
        return optimizerTimeoutMs;
    }

    public void setOptimizerTimeoutMs(long optimizerTimeoutMs) {
        this.optimizerTimeoutMs = optimizerTimeoutMs;
    }

    public int getMinUsefulRunLength() {
        return minUsefulRunLength;
    }

    public void setMinUsefulRunLength(int minUsefulRunLength) {
        this.minUsefulRunLength = minUsefulRunLength;
    }

    public double getFragmentPenaltyWeight() {
        return fragmentPenaltyWeight;
    }

    public void setFragmentPenaltyWeight(double fragmentPenaltyWeight) {
        this.fragmentPenaltyWeight = fragmentPenaltyWeight;
    }

    public double getContiguityBonusWeight() {
        return contiguityBonusWeight;
    }

    public void setContiguityBonusWeight(double contiguityBonusWeight) {
        this.contiguityBonusWeight = contiguityBonusWeight;
    }

    public double getScarcityPreservationPenalty() {
        return scarcityPreservationPenalty;
    }

    public void setScarcityPreservationPenalty(double scarcityPreservationPenalty) {
        this.scarcityPreservationPenalty = scarcityPreservationPenalty;
    }

    public ScoringWeightsConfig getWeights() {
        return weights;
    }

    public void setWeights(ScoringWeightsConfig weights) {
        this.weights = weights;
    }

    public AllocationFeatureFlags getFeatures() {
        return features;
    }

    public void setFeatures(AllocationFeatureFlags features) {
        this.features = features;
    }
}
