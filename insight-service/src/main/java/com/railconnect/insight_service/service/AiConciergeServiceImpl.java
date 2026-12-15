package com.railconnect.insight_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.insight_service.ai.AiChatService;
import com.railconnect.insight_service.ai.AiUnavailableException;
import com.railconnect.insight_service.ai.config.AiProperties;
import com.railconnect.insight_service.ai.policy.AiIntent;
import com.railconnect.insight_service.ai.policy.AiPolicyService;
import com.railconnect.insight_service.ai.policy.AiTurnDecision;
import com.railconnect.insight_service.ai.tools.RailwayTools;
import com.railconnect.insight_service.ai.tools.ToolCallerContext;
import com.railconnect.insight_service.dto.ChatRequest;
import com.railconnect.insight_service.dto.ChatResponse;
import com.railconnect.insight_service.entity.ChatConversation;
import com.railconnect.insight_service.entity.ChatMessage;
import com.railconnect.insight_service.repository.ChatConversationRepository;
import com.railconnect.insight_service.repository.ChatMessageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AiConciergeServiceImpl implements AiConciergeService {

    private static final Logger log = LoggerFactory.getLogger(AiConciergeServiceImpl.class);

    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final RailwayTools railwayTools;
    private final AiChatService aiChatService;
    private final AiProperties aiProperties;
    private final ToolCallerContext toolCallerContext;
    private final AiPolicyService aiPolicyService;

    public AiConciergeServiceImpl(ChatConversationRepository conversationRepository,
                                  ChatMessageRepository messageRepository,
                                  RailwayTools railwayTools,
                                  AiChatService aiChatService,
                                  AiProperties aiProperties,
                                  ToolCallerContext toolCallerContext,
                                  AiPolicyService aiPolicyService) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.railwayTools = railwayTools;
        this.aiChatService = aiChatService;
        this.aiProperties = aiProperties;
        this.toolCallerContext = toolCallerContext;
        this.aiPolicyService = aiPolicyService;
    }

    @Override
    public ChatResponse chat(String userId, ChatRequest request) {
        String effectiveUserId = (userId != null && !userId.isBlank()) ? userId : "guest-user";
        ChatConversation conversation = getOrCreateConversation(effectiveUserId, request.getConversationId(), request.getMessage());
        AiIntent previousIntent = resolvePreviousIntent(conversation.getId());

        // Save User Message
        ChatMessage userMessage = new ChatMessage(
                UUID.randomUUID().toString(),
                conversation,
                "USER",
                request.getMessage(),
                null
        );
        messageRepository.save(userMessage);

        // Execute prompt using Spring AI ChatClient with real tool calling; toolsExecuted
        // reflects tools genuinely invoked by the model (ToolInvocationTracker), not a guess.
        String assistantReply;
        List<String> toolsExecuted;
        if (!aiProperties.getFeatures().isConciergeEnabled()) {
            assistantReply = "The AI Concierge feature is currently disabled.";
            toolsExecuted = List.of();
        } else {
            // Policy is evaluated before any model call: an out-of-scope or injection-style turn
            // is refused here, so it costs zero tool invocations and zero model tokens.
            AiTurnDecision decision = aiPolicyService.evaluate(request.getMessage(), previousIntent);
            if (!decision.isAllowed()) {
                assistantReply = decision.refusalMessage();
                toolsExecuted = List.of();
            } else {
                try {
                    // Bind the authenticated caller for the duration of the tool-calling turn so
                    // singleton @Tool beans can enforce ownership. An anonymous turn is bound as
                    // null, which the PNR tool refuses outright.
                    boolean authenticated = !"guest-user".equals(effectiveUserId);
                    toolCallerContext.setCaller(authenticated ? effectiveUserId : null);
                    toolCallerContext.setIntent(decision.intent());
                    // Bind the turn's budget so each tool invocation is charged against it.
                    toolCallerContext.setBudget(decision.budget());
                    try {
                        assistantReply = aiChatService.chat(conversation.getId(), request.getMessage(), decision.tools());
                        toolsExecuted = railwayTools.drainInvokedTools();
                    } finally {
                        toolCallerContext.clear();
                    }
                } catch (AiUnavailableException ex) {
                    log.warn("AI Concierge unavailable: {}", ex.getMessage());
                    assistantReply = "The AI Concierge is temporarily unavailable. Please try again shortly, or use the "
                            + "schedule/PNR/availability screens directly.";
                    toolsExecuted = List.of();
                } catch (Exception ex) {
                    log.warn("AI Concierge execution error, falling back gracefully: {}", ex.getMessage(), ex);
                    assistantReply = "I can assist you with live train schedules, seat availability, booking status, and station amenities. "
                            + "Please check the live schedule or PNR screens directly while our AI models re-synchronize.";
                    toolsExecuted = List.of();
                }
            }
        }

        // Save Assistant Message
        ChatMessage assistantMessage = new ChatMessage(
                UUID.randomUUID().toString(),
                conversation,
                "ASSISTANT",
                assistantReply,
                toolsExecuted.isEmpty() ? null : String.join(",", toolsExecuted)
        );
        messageRepository.save(assistantMessage);

        conversation.setUpdatedAt(Instant.now());
        conversationRepository.save(conversation);

        return new ChatResponse(conversation.getId(), assistantReply, toolsExecuted);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChatConversation> getUserConversations(String userId) {
        List<ChatConversation> conversations = conversationRepository.findByUserIdOrderByUpdatedAtDesc(userId);
        if (conversations.isEmpty()) {
            return conversations;
        }

        List<String> conversationIds = conversations.stream()
                .map(ChatConversation::getId)
                .toList();

        Map<String, Long> countsByConvId = new HashMap<>();
        for (Object[] row : messageRepository.countMessagesByConversationIds(conversationIds)) {
            countsByConvId.put((String) row[0], ((Number) row[1]).longValue());
        }

        Map<String, String> latestTextByConvId = new HashMap<>();
        for (ChatMessage msg : messageRepository.findLatestMessagesByConversationIds(conversationIds)) {
            latestTextByConvId.put(msg.getConversationId(), msg.getContent());
        }

        for (ChatConversation conv : conversations) {
            conv.setMessageCount(countsByConvId.getOrDefault(conv.getId(), 0L));
            conv.setLastMessage(latestTextByConvId.get(conv.getId()));
        }
        return conversations;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChatMessage> getConversationMessages(String conversationId, String userId) {
        // Ownership is enforced here, not only at the controller, so no future caller can
        // read another user's conversation by supplying a guessed id.
        conversationRepository.findByIdAndUserId(conversationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Conversation not found: " + conversationId));
        return messageRepository.findByConversationIdOrderByCreatedAtAsc(conversationId);
    }

    @Override
    @Transactional
    public void deleteConversation(String conversationId, String userId) {
        ChatConversation conversation = conversationRepository.findByIdAndUserId(conversationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Conversation not found: " + conversationId));
        clearMemoryBestEffort(conversationId);
        conversationRepository.delete(conversation);
    }

    @Override
    @Transactional
    public void deleteAllConversations(String userId) {
        List<ChatConversation> conversations = conversationRepository.findByUserIdOrderByUpdatedAtDesc(userId);
        if (conversations.isEmpty()) {
            return;
        }
        for (ChatConversation conv : conversations) {
            clearMemoryBestEffort(conv.getId());
        }
        conversationRepository.deleteAll(conversations);
    }

    private void clearMemoryBestEffort(String conversationId) {
        try {
            aiChatService.clearConversationMemory(conversationId);
        } catch (Exception ex) {
            log.warn("Failed to clear chat memory for conversation {}: {}", conversationId, ex.getMessage());
        }
    }

    private AiIntent resolvePreviousIntent(String conversationId) {
        List<ChatMessage> history = messageRepository.findByConversationIdOrderByCreatedAtAsc(conversationId);
        for (int i = history.size() - 1; i >= 0; i--) {
            ChatMessage msg = history.get(i);
            if ("USER".equalsIgnoreCase(msg.getSender())) {
                AiIntent classified = aiPolicyService.classifyIntent(msg.getContent());
                if (classified != AiIntent.OUT_OF_SCOPE) {
                    return classified;
                }
            }
        }
        return null;
    }

    private ChatConversation getOrCreateConversation(String userId, String conversationId, String firstMessage) {
        if (conversationId != null && !conversationId.isBlank()) {
            return conversationRepository.findByIdAndUserId(conversationId, userId)
                    .orElseGet(() -> createNewConversation(userId, firstMessage));
        }
        return createNewConversation(userId, firstMessage);
    }

    private ChatConversation createNewConversation(String userId, String firstMessage) {
        String title = (firstMessage != null && firstMessage.length() > 30)
                ? firstMessage.substring(0, 30) + "..."
                : (firstMessage != null ? firstMessage : "New Conversation");
        ChatConversation conversation = new ChatConversation(UUID.randomUUID().toString(), userId, title);
        return conversationRepository.save(conversation);
    }
}
