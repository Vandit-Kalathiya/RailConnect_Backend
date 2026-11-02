package com.railconnect.insight_service.repository;

import com.railconnect.insight_service.entity.ChatConversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChatConversationRepository extends JpaRepository<ChatConversation, String> {
    List<ChatConversation> findByUserIdOrderByUpdatedAtDesc(String userId);

    /**
     * Owner-scoped lookup. Use this instead of {@code findById} whenever a conversation is
     * being read on behalf of a caller, so a guessed conversation id cannot expose another
     * user's history (see the blueprint's conversation-ownership requirement).
     */
    Optional<ChatConversation> findByIdAndUserId(String id, String userId);
}
