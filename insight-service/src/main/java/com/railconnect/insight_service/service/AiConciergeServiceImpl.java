package com.railconnect.insight_service.service;

import com.railconnect.insight_service.dto.ChatRequest;
import com.railconnect.insight_service.dto.ChatResponse;
import com.railconnect.insight_service.entity.ChatConversation;
import com.railconnect.insight_service.entity.ChatMessage;
import com.railconnect.insight_service.repository.ChatConversationRepository;
import com.railconnect.insight_service.repository.ChatMessageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AiConciergeServiceImpl implements AiConciergeService {

    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final AiToolRegistry toolRegistry;

    public AiConciergeServiceImpl(ChatConversationRepository conversationRepository,
                                  ChatMessageRepository messageRepository,
                                  AiToolRegistry toolRegistry) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.toolRegistry = toolRegistry;
    }

    @Override
    @Transactional
    public ChatResponse chat(String userId, ChatRequest request) {
        ChatConversation conversation;
        if (request.getConversationId() != null && !request.getConversationId().isBlank()) {
            conversation = conversationRepository.findById(request.getConversationId())
                    .orElseGet(() -> createNewConversation(userId, request.getMessage()));
        } else {
            conversation = createNewConversation(userId, request.getMessage());
        }

        // Save User Message
        ChatMessage userMessage = new ChatMessage(
                UUID.randomUUID().toString(),
                conversation,
                "USER",
                request.getMessage(),
                null
        );
        messageRepository.save(userMessage);

        // Process message with Tool Calling
        List<String> toolsExecuted = new ArrayList<>();
        String assistantReply = executeIntentsAndGenerateReply(request.getMessage(), toolsExecuted);

        // Save Assistant Message
        ChatMessage assistantMessage = new ChatMessage(
                UUID.randomUUID().toString(),
                conversation,
                "ASSISTANT",
                assistantReply,
                String.join(",", toolsExecuted)
        );
        messageRepository.save(assistantMessage);

        conversation.setUpdatedAt(Instant.now());
        conversationRepository.save(conversation);

        return new ChatResponse(conversation.getId(), assistantReply, toolsExecuted);
    }

    private ChatConversation createNewConversation(String userId, String firstMessage) {
        String title = firstMessage.length() > 30 ? firstMessage.substring(0, 30) + "..." : firstMessage;
        ChatConversation conversation = new ChatConversation(UUID.randomUUID().toString(), userId, title);
        return conversationRepository.save(conversation);
    }

    private String executeIntentsAndGenerateReply(String query, List<String> toolsExecuted) {
        String lower = query.toLowerCase();

        // 1. PNR Status Intent
        Pattern pnrPattern = Pattern.compile("\\b(\\d{10})\\b");
        Matcher pnrMatcher = pnrPattern.matcher(query);
        if (pnrMatcher.find() || lower.contains("pnr")) {
            String pnr = pnrMatcher.find() ? pnrMatcher.group(1) : "2849102847";
            toolsExecuted.add("PnrStatusTool");
            String toolResult = toolRegistry.checkPnrStatus(pnr);
            return String.format("Here is the latest status for your journey: %s. Anything else I can assist you with?", toolResult);
        }

        // 2. Availability Intent
        if (lower.contains("available") || lower.contains("seat") || lower.contains("berth") || lower.contains("quota")) {
            toolsExecuted.add("SeatAvailabilityTool");
            String toolResult = toolRegistry.checkSeatAvailability("12951", "3A");
            return String.format("I checked the seat inventory for you: %s. Would you like me to reserve a hold for this train?", toolResult);
        }

        // 3. Train Schedule / Search Intent
        if (lower.contains("train") || lower.contains("delhi") || lower.contains("mumbai") || lower.contains("schedule")) {
            toolsExecuted.add("TrainScheduleTool");
            String toolResult = toolRegistry.searchTrainSchedules("NDLS", "MMCT");
            return String.format("Here are the optimal train options found for your route: %s. Please let me know if you want detailed timing or fare predictions!", toolResult);
        }

        // 4. Station Info Intent
        if (lower.contains("station") || lower.contains("platform") || lower.contains("lounge")) {
            toolsExecuted.add("StationInfoTool");
            String toolResult = toolRegistry.getStationDetails("NDLS");
            return String.format("Station Details: %s.", toolResult);
        }

        // Default Railway Concierge Assistant response
        return "Hello! I am RailConnect AI Concierge. I can help you check live train schedules, seat availability, PNR status, platform amenities, or predict dynamic fares. How can I assist your journey today?";
    }
}
