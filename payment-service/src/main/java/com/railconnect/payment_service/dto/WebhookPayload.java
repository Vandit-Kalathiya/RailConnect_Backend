package com.railconnect.payment_service.dto;

import java.util.Map;

public class WebhookPayload {
    private String eventId;
    private String eventType;
    private String gateway;
    private Map<String, Object> data;

    public WebhookPayload() {}

    public WebhookPayload(String eventId, String eventType, String gateway, Map<String, Object> data) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.gateway = gateway;
        this.data = data;
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getGateway() {
        return gateway;
    }

    public void setGateway(String gateway) {
        this.gateway = gateway;
    }

    public Map<String, Object> getData() {
        return data;
    }

    public void setData(Map<String, Object> data) {
        this.data = data;
    }
}
