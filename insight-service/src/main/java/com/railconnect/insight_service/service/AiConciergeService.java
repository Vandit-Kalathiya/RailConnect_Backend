package com.railconnect.insight_service.service;

import com.railconnect.insight_service.dto.ChatRequest;
import com.railconnect.insight_service.dto.ChatResponse;
import com.railconnect.insight_service.entity.ChatConversation;
import com.railconnect.insight_service.entity.ChatMessage;

import java.util.List;

public interface AiConciergeService {

    ChatResponse chat(String userId, ChatRequest request);

    List<ChatConversation> getUserConversations(String userId);

    /**
     * Returns the messages of {@code conversationId} only when it belongs to {@code userId}.
     * Throws {@link com.railconnect.common.exception.ResourceNotFoundException} when the
     * conversation does not exist or is owned by someone else, so callers cannot probe for
     * the existence of another user's conversation.
     */
    List<ChatMessage> getConversationMessages(String conversationId, String userId);

    /**
     * Deletes {@code conversationId} and its messages only when it belongs to {@code userId}.
     * Throws {@link com.railconnect.common.exception.ResourceNotFoundException} when missing
     * or owned by another user.
     */
    void deleteConversation(String conversationId, String userId);

    /**
     * Deletes all conversations owned by {@code userId}.
     */
    void deleteAllConversations(String userId);
}
