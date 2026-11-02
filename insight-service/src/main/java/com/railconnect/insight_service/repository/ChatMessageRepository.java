package com.railconnect.insight_service.repository;

import com.railconnect.insight_service.entity.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ChatMessageRepository extends JpaRepository<ChatMessage, String> {

    /**
     * Messages of one conversation in chronological order.
     * <p>
     * Written as an explicit query against the {@code conversation.id} association: the
     * derived-name form ({@code findByConversationId...}) does not resolve, because
     * {@link ChatMessage} exposes {@code conversation}, not a {@code conversationId} field.
     */
    @Query("SELECT m FROM ChatMessage m WHERE m.conversation.id = :conversationId ORDER BY m.createdAt ASC")
    List<ChatMessage> findByConversationIdOrderByCreatedAtAsc(@Param("conversationId") String conversationId);
}
