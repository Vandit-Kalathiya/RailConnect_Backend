package com.railconnect.train_catalog_service.allocation.config;

import java.util.HashMap;
import java.util.Map;

public class ScoringWeightsConfig {

    private double lowerBerthMatched = 100.0;
    private double upperBerthMatched = 60.0;
    private double middleBerthMatched = 50.0;
    private double sideLowerMatched = 80.0;
    private double sideUpperMatched = 50.0;
    private double windowMatched = 70.0;
    private double aisleMatched = 40.0;
    private double preferredCoachMatched = 60.0;
    private double companionProximity = 120.0;
    private double familyAdjacency = 150.0;
    private double sameCoachCompanion = 50.0;
    private double unwantedBerthPenalty = 80.0;
    private double nearLavatoryPenalty = 60.0;
    private double fragmentationPenalty = 100.0;
    private double scarceInventoryPenalty = 120.0;
    private double coachBalancingBonus = 30.0;
    private double fairnessWeight = 40.0;

    private Map<String, Double> customWeights = new HashMap<>();

    public double forStrategy(String strategyName) {
        if (customWeights.containsKey(strategyName)) {
            return customWeights.get(strategyName);
        }
        return switch (strategyName) {
            case "BerthPreference" -> 1.0;
            case "PositionPreference" -> 1.0;
            case "CoachPreference" -> 1.0;
            case "GroupProximity" -> 1.0;
            case "InventoryImpact" -> 1.0;
            case "Fairness" -> 1.0;
            case "OperationalConstraint" -> 1.0;
            default -> 1.0;
        };
    }

    public double getLowerBerthMatched() {
        return lowerBerthMatched;
    }

    public void setLowerBerthMatched(double lowerBerthMatched) {
        this.lowerBerthMatched = lowerBerthMatched;
    }

    public double getUpperBerthMatched() {
        return upperBerthMatched;
    }

    public void setUpperBerthMatched(double upperBerthMatched) {
        this.upperBerthMatched = upperBerthMatched;
    }

    public double getMiddleBerthMatched() {
        return middleBerthMatched;
    }

    public void setMiddleBerthMatched(double middleBerthMatched) {
        this.middleBerthMatched = middleBerthMatched;
    }

    public double getSideLowerMatched() {
        return sideLowerMatched;
    }

    public void setSideLowerMatched(double sideLowerMatched) {
        this.sideLowerMatched = sideLowerMatched;
    }

    public double getSideUpperMatched() {
        return sideUpperMatched;
    }

    public void setSideUpperMatched(double sideUpperMatched) {
        this.sideUpperMatched = sideUpperMatched;
    }

    public double getWindowMatched() {
        return windowMatched;
    }

    public void setWindowMatched(double windowMatched) {
        this.windowMatched = windowMatched;
    }

    public double getAisleMatched() {
        return aisleMatched;
    }

    public void setAisleMatched(double aisleMatched) {
        this.aisleMatched = aisleMatched;
    }

    public double getPreferredCoachMatched() {
        return preferredCoachMatched;
    }

    public void setPreferredCoachMatched(double preferredCoachMatched) {
        this.preferredCoachMatched = preferredCoachMatched;
    }

    public double getCompanionProximity() {
        return companionProximity;
    }

    public void setCompanionProximity(double companionProximity) {
        this.companionProximity = companionProximity;
    }

    public double getFamilyAdjacency() {
        return familyAdjacency;
    }

    public void setFamilyAdjacency(double familyAdjacency) {
        this.familyAdjacency = familyAdjacency;
    }

    public double getSameCoachCompanion() {
        return sameCoachCompanion;
    }

    public void setSameCoachCompanion(double sameCoachCompanion) {
        this.sameCoachCompanion = sameCoachCompanion;
    }

    public double getUnwantedBerthPenalty() {
        return unwantedBerthPenalty;
    }

    public void setUnwantedBerthPenalty(double unwantedBerthPenalty) {
        this.unwantedBerthPenalty = unwantedBerthPenalty;
    }

    public double getNearLavatoryPenalty() {
        return nearLavatoryPenalty;
    }

    public void setNearLavatoryPenalty(double nearLavatoryPenalty) {
        this.nearLavatoryPenalty = nearLavatoryPenalty;
    }

    public double getFragmentationPenalty() {
        return fragmentationPenalty;
    }

    public void setFragmentationPenalty(double fragmentationPenalty) {
        this.fragmentationPenalty = fragmentationPenalty;
    }

    public double getScarceInventoryPenalty() {
        return scarceInventoryPenalty;
    }

    public void setScarceInventoryPenalty(double scarceInventoryPenalty) {
        this.scarceInventoryPenalty = scarceInventoryPenalty;
    }

    public double getCoachBalancingBonus() {
        return coachBalancingBonus;
    }

    public void setCoachBalancingBonus(double coachBalancingBonus) {
        this.coachBalancingBonus = coachBalancingBonus;
    }

    public double getFairnessWeight() {
        return fairnessWeight;
    }

    public void setFairnessWeight(double fairnessWeight) {
        this.fairnessWeight = fairnessWeight;
    }

    public Map<String, Double> getCustomWeights() {
        return customWeights;
    }

    public void setCustomWeights(Map<String, Double> customWeights) {
        this.customWeights = customWeights;
    }
}
