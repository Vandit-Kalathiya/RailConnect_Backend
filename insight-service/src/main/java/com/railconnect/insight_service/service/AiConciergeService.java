package com.railconnect.insight_service.service;

import com.railconnect.insight_service.dto.ChatRequest;
import com.railconnect.insight_service.dto.ChatResponse;
import com.railconnect.insight_service.entity.ChatConversation;
import com.railconnect.insight_service.entity.ChatMessage;

import java.util.List;

public interface AiConciergeService {

    ChatResponse chat(String userId, ChatRequest request);

    List<ChatConversation> getUserConversations(String userId);

    List<ChatMessage> getConversationMessages(String conversationId);
}
