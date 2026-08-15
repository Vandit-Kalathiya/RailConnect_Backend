package com.railconnect.insight_service.dto;

import jakarta.validation.constraints.NotBlank;

public class ChatRequest {

    private String conversationId;

    @NotBlank(message = "Prompt message is required")
    private String message;

    public ChatRequest() {}

    public ChatRequest(String conversationId, String message) {
        this.conversationId = conversationId;
        this.message = message;
    }

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
