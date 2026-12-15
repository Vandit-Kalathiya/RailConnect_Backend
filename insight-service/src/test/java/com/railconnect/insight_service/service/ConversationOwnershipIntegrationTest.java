package com.railconnect.insight_service.service;

import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.insight_service.entity.ChatConversation;
import com.railconnect.insight_service.entity.ChatMessage;
import com.railconnect.insight_service.repository.ChatConversationRepository;
import com.railconnect.insight_service.repository.ChatMessageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Proves the conversation-ownership boundary against a real database rather than a mock,
 * so a regression in the repository query itself cannot pass unnoticed.
 */
@SpringBootTest
@ActiveProfiles("test")
class ConversationOwnershipIntegrationTest {

    @Autowired
    private ChatConversationRepository conversationRepository;

    @Autowired
    private ChatMessageRepository messageRepository;

    @Autowired
    private AiConciergeService conciergeService;

    private static final String OWNER = "owner-user-1";
    private static final String ATTACKER = "attacker-user-2";

    private String conversationId;

    @BeforeEach
    void seed() {
        messageRepository.deleteAll();
        conversationRepository.deleteAll();

        ChatConversation conversation = conversationRepository.save(
                new ChatConversation("conv-owned-1", OWNER, "Owner's private chat"));
        conversationId = conversation.getId();
        messageRepository.save(new ChatMessage(
                "msg-owned-1", conversation, "USER", "My private travel plans", null));
    }

    @Test
    void ownerCanReadOwnConversationMessages() {
        List<ChatMessage> messages = conciergeService.getConversationMessages(conversationId, OWNER);

        assertEquals(1, messages.size());
        assertEquals("My private travel plans", messages.get(0).getContent());
    }

    @Test
    void anotherUserCannotReadTheConversationEvenWithTheExactId() {
        assertThrows(ResourceNotFoundException.class,
                () -> conciergeService.getConversationMessages(conversationId, ATTACKER));
    }

    @Test
    void unknownConversationIdIsAlsoNotFound() {
        assertThrows(ResourceNotFoundException.class,
                () -> conciergeService.getConversationMessages("does-not-exist", OWNER));
    }

    @Test
    void guestIdentityCannotReadARealUsersConversation() {
        assertThrows(ResourceNotFoundException.class,
                () -> conciergeService.getConversationMessages(conversationId, "guest-user"));
    }

    @Test
    void ownerScopedLookupDoesNotReturnAnotherUsersConversation() {
        assertTrue(conversationRepository.findByIdAndUserId(conversationId, OWNER).isPresent());
        assertTrue(conversationRepository.findByIdAndUserId(conversationId, ATTACKER).isEmpty());
    }

    @Test
    void getUserConversationsIncludesLastMessageAndCount() {
        ChatConversation conv = conversationRepository.findByIdAndUserId(conversationId, OWNER).orElseThrow();
        messageRepository.save(new ChatMessage(
                "msg-owned-2", conv, "ASSISTANT", "Here are your travel options.", null));

        List<ChatConversation> list = conciergeService.getUserConversations(OWNER);
        assertEquals(1, list.size());
        assertEquals(2L, list.get(0).getMessageCount());
        assertEquals("Here are your travel options.", list.get(0).getLastMessage());
    }

    @Test
    void anotherUserCannotDeleteOwnersConversation() {
        assertThrows(ResourceNotFoundException.class,
                () -> conciergeService.deleteConversation(conversationId, ATTACKER));
        assertTrue(conversationRepository.findByIdAndUserId(conversationId, OWNER).isPresent());
    }

    @Test
    void ownerCanDeleteOwnConversationAndMessages() {
        conciergeService.deleteConversation(conversationId, OWNER);

        assertTrue(conversationRepository.findByIdAndUserId(conversationId, OWNER).isEmpty());
        assertTrue(messageRepository.findByConversationIdOrderByCreatedAtAsc(conversationId).isEmpty());
    }

    @Test
    void ownerCanDeleteAllOwnConversationsWithoutAffectingOthers() {
        ChatConversation otherConv = conversationRepository.save(
                new ChatConversation("conv-attacker-1", ATTACKER, "Attacker chat"));
        messageRepository.save(new ChatMessage(
                "msg-attacker-1", otherConv, "USER", "Attacker query", null));

        conciergeService.deleteAllConversations(OWNER);

        assertTrue(conciergeService.getUserConversations(OWNER).isEmpty());
        assertEquals(1, conciergeService.getUserConversations(ATTACKER).size());
    }
}
