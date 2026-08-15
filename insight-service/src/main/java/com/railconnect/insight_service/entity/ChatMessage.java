package com.railconnect.insight_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "chat_messages")
public class ChatMessage {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id;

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
    private Instant createdAt;

    public ChatMessage() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = Instant.now();
    }

    public ChatMessage(String id, ChatConversation conversation, String sender, String content, String toolsCalled) {
        this.id = id != null ? id : UUID.randomUUID().toString();
        this.conversation = conversation;
        this.sender = sender;
        this.content = content;
        this.toolsCalled = toolsCalled;
        this.createdAt = Instant.now();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public ChatConversation getConversation() {
        return conversation;
    }

    public void setConversation(ChatConversation conversation) {
        this.conversation = conversation;
    }

    public String getSender() {
        return sender;
    }

    public void setSender(String sender) {
        this.sender = sender;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getToolsCalled() {
        return toolsCalled;
    }

    public void setToolsCalled(String toolsCalled) {
        this.toolsCalled = toolsCalled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
