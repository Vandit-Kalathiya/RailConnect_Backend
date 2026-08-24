package com.railconnect.insight_service.ai.config;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Bounded conversation memory for the AI Concierge, backed by the JDBC-persisted
 * {@link ChatMemoryRepository} auto-configured by {@code spring-ai-starter-model-chat-memory-repository-jdbc}
 * (survives restarts, unlike the previous in-memory implementation).
 * <p>
 * Only the last {@value #MAX_MESSAGES} messages per conversation are kept in the working
 * window sent to the LLM, keeping token usage bounded regardless of how long a
 * conversation grows in the durable {@code chat_conversations}/{@code chat_messages} tables.
 */
@Configuration
public class ChatMemoryConfig {

    private static final int MAX_MESSAGES = 20;

    @Bean
    public ChatMemory chatMemory(ChatMemoryRepository chatMemoryRepository) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(chatMemoryRepository)
                .maxMessages(MAX_MESSAGES)
                .build();
    }
}
