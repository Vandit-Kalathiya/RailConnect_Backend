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

    @Query("SELECT m.conversation.id, COUNT(m) FROM ChatMessage m WHERE m.conversation.id IN :conversationIds GROUP BY m.conversation.id")
    List<Object[]> countMessagesByConversationIds(@Param("conversationIds") List<String> conversationIds);

    @Query("SELECT m FROM ChatMessage m WHERE m.conversation.id IN :conversationIds "
            + "AND m.createdAt = (SELECT MAX(m2.createdAt) FROM ChatMessage m2 WHERE m2.conversation.id = m.conversation.id)")
    List<ChatMessage> findLatestMessagesByConversationIds(@Param("conversationIds") List<String> conversationIds);
}
