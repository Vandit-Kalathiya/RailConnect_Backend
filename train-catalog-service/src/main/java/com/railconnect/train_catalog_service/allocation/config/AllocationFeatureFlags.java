package com.railconnect.train_catalog_service.allocation.config;

public class AllocationFeatureFlags {

    private boolean enabled = true;
    private boolean preferenceScoringEnabled = true;
    private boolean groupOptimizationEnabled = true;
    private boolean inventoryOptimizationEnabled = true;
    private boolean cpSatEnabled = false;
    private boolean shadowModeEnabled = false;
    private boolean manualSelectionEnabled = true;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isPreferenceScoringEnabled() {
        return preferenceScoringEnabled;
    }

    public void setPreferenceScoringEnabled(boolean preferenceScoringEnabled) {
        this.preferenceScoringEnabled = preferenceScoringEnabled;
    }

    public boolean isGroupOptimizationEnabled() {
        return groupOptimizationEnabled;
    }

    public void setGroupOptimizationEnabled(boolean groupOptimizationEnabled) {
        this.groupOptimizationEnabled = groupOptimizationEnabled;
    }

    public boolean isInventoryOptimizationEnabled() {
        return inventoryOptimizationEnabled;
    }

    public void setInventoryOptimizationEnabled(boolean inventoryOptimizationEnabled) {
        this.inventoryOptimizationEnabled = inventoryOptimizationEnabled;
    }

    public boolean isCpSatEnabled() {
        return cpSatEnabled;
    }

    public void setCpSatEnabled(boolean cpSatEnabled) {
        this.cpSatEnabled = cpSatEnabled;
    }

    public boolean isShadowModeEnabled() {
        return shadowModeEnabled;
    }

    public void setShadowModeEnabled(boolean shadowModeEnabled) {
        this.shadowModeEnabled = shadowModeEnabled;
    }

    public boolean isManualSelectionEnabled() {
        return manualSelectionEnabled;
    }

    public void setManualSelectionEnabled(boolean manualSelectionEnabled) {
        this.manualSelectionEnabled = manualSelectionEnabled;
    }
}
