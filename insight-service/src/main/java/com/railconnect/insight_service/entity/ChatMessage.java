package com.railconnect.insight_service.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "chat_messages")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatMessage {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    @Builder.Default
    private String id = UUID.randomUUID().toString();

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversation_id", nullable = false)
    private ChatConversation conversation;

    @Column(name = "sender", length = 20, nullable = false)
    private String sender; // "USER", "ASSISTANT", "SYSTEM"

    @Column(name = "content", columnDefinition = "TEXT", nullable = false)
    private String content;

    @Column(name = "tools_called", columnDefinition = "TEXT")
    private String toolsCalled;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    public ChatMessage(String id, ChatConversation conversation, String sender, String content, String toolsCalled) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.conversation = conversation;
        this.sender = sender;
        this.content = content;
        this.toolsCalled = toolsCalled;
        this.createdAt = Instant.now();
    }

    @JsonProperty("conversationId")
    public String getConversationId() {
        return conversation != null ? conversation.getId() : null;
    }
}
