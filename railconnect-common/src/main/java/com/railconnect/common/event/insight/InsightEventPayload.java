package com.railconnect.common.event.insight;

import java.io.Serializable;
import java.time.Instant;
import java.util.Map;

public class InsightEventPayload implements Serializable {

    private String insightId;
    private String userId;           // null if broadcast / public insight
    private String type;             // RECOMMENDATION, DELAY_ALERT, SURGE_PRICING, CONCIERGE_TIP
    private String title;
    private String summary;
    private String category;         // TRAVEL, PRICING, DELAY, MEAL, STATION
    private Map<String, Object> data;
    private String severity;         // INFO, WARNING, CRITICAL, SUCCESS
    private Instant createdAt;

    public InsightEventPayload() {
        this.createdAt = Instant.now();
    }

    public InsightEventPayload(String insightId, String userId, String type, String title,
                               String summary, String category, Map<String, Object> data,
                               String severity) {
        this.insightId = insightId;
        this.userId = userId;
        this.type = type;
        this.title = title;
        this.summary = summary;
        this.category = category;
        this.data = data;
        this.severity = severity;
        this.createdAt = Instant.now();
    }

    public String getInsightId() {
        return insightId;
    }

    public void setInsightId(String insightId) {
        this.insightId = insightId;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public Map<String, Object> getData() {
        return data;
    }

    public void setData(Map<String, Object> data) {
        this.data = data;
    }

    public String getSeverity() {
        return severity;
    }

    public void setSeverity(String severity) {
        this.severity = severity;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
