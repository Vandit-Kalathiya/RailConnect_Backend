package com.railconnect.insight_service.dto;

import java.util.List;

public class ChatResponse {
    private String conversationId;
    private String reply;
    private List<String> toolsExecuted;

    public ChatResponse() {}

    public ChatResponse(String conversationId, String reply, List<String> toolsExecuted) {
        this.conversationId = conversationId;
        this.reply = reply;
        this.toolsExecuted = toolsExecuted;
    }

    public String getConversationId() {
        return conversationId;
    }

    public void setConversationId(String conversationId) {
        this.conversationId = conversationId;
    }

    public String getReply() {
        return reply;
    }

    public void setReply(String reply) {
        this.reply = reply;
    }

    public List<String> getToolsExecuted() {
        return toolsExecuted;
    }

    public void setToolsExecuted(List<String> toolsExecuted) {
        this.toolsExecuted = toolsExecuted;
    }
}
