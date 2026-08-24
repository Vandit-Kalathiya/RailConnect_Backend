package com.railconnect.insight_service.dto;

import java.util.Map;

public class AiProviderStatusDto {

    private String activeProvider;
    private String activeModel;
    private boolean geminiEnabled;
    private boolean geminiAvailable;
    private String geminiModel;
    private boolean openaiEnabled;
    private boolean openaiAvailable;
    private String openaiModel;
    private String priorityRule;
    private Map<String, Object> details;

    public AiProviderStatusDto() {}

    public AiProviderStatusDto(String activeProvider, String activeModel,
                               boolean geminiEnabled, boolean geminiAvailable, String geminiModel,
                               boolean openaiEnabled, boolean openaiAvailable, String openaiModel,
                               String priorityRule, Map<String, Object> details) {
        this.activeProvider = activeProvider;
        this.activeModel = activeModel;
        this.geminiEnabled = geminiEnabled;
        this.geminiAvailable = geminiAvailable;
        this.geminiModel = geminiModel;
        this.openaiEnabled = openaiEnabled;
        this.openaiAvailable = openaiAvailable;
        this.openaiModel = openaiModel;
        this.priorityRule = priorityRule;
        this.details = details;
    }

    public String getActiveProvider() {
        return activeProvider;
    }

    public void setActiveProvider(String activeProvider) {
        this.activeProvider = activeProvider;
    }

    public String getActiveModel() {
        return activeModel;
    }

    public void setActiveModel(String activeModel) {
        this.activeModel = activeModel;
    }

    public boolean isGeminiEnabled() {
        return geminiEnabled;
    }

    public void setGeminiEnabled(boolean geminiEnabled) {
        this.geminiEnabled = geminiEnabled;
    }

    public boolean isGeminiAvailable() {
        return geminiAvailable;
    }

    public void setGeminiAvailable(boolean geminiAvailable) {
        this.geminiAvailable = geminiAvailable;
    }

    public String getGeminiModel() {
        return geminiModel;
    }

    public void setGeminiModel(String geminiModel) {
        this.geminiModel = geminiModel;
    }

    public boolean isOpenaiEnabled() {
        return openaiEnabled;
    }

    public void setOpenaiEnabled(boolean openaiEnabled) {
        this.openaiEnabled = openaiEnabled;
    }

    public boolean isOpenaiAvailable() {
        return openaiAvailable;
    }

    public void setOpenaiAvailable(boolean openaiAvailable) {
        this.openaiAvailable = openaiAvailable;
    }

    public String getOpenaiModel() {
        return openaiModel;
    }

    public void setOpenaiModel(String openaiModel) {
        this.openaiModel = openaiModel;
    }

    public String getPriorityRule() {
        return priorityRule;
    }

    public void setPriorityRule(String priorityRule) {
        this.priorityRule = priorityRule;
    }

    public Map<String, Object> getDetails() {
        return details;
    }

    public void setDetails(Map<String, Object> details) {
        this.details = details;
    }
}
