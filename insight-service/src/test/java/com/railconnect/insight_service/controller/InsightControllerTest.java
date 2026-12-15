package com.railconnect.insight_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.exception.GlobalExceptionHandler;
import com.railconnect.insight_service.ai.AiChatService;
import com.railconnect.insight_service.dto.AiAvailabilityDto;
import com.railconnect.insight_service.dto.AiOperationalInsightDto;
import com.railconnect.insight_service.dto.AiProviderStatusDto;
import com.railconnect.insight_service.dto.ChatRequest;
import com.railconnect.insight_service.dto.ChatResponse;
import com.railconnect.insight_service.dto.DelayPredictionResponse;
import com.railconnect.insight_service.dto.RecommendationDto;
import com.railconnect.insight_service.service.AiConciergeService;
import com.railconnect.insight_service.service.AnalyticsService;
import com.railconnect.insight_service.service.DelayPredictionService;
import com.railconnect.insight_service.service.PricingPredictionService;
import com.railconnect.insight_service.service.RecommendationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class InsightControllerTest {

    private MockMvc mockMvc;

    @Mock
    private AiConciergeService conciergeService;

    @Mock
    private PricingPredictionService pricingService;

    @Mock
    private DelayPredictionService delayService;

    @Mock
    private RecommendationService recommendationService;

    @Mock
    private AnalyticsService analyticsService;

    @Mock
    private AiChatService aiChatService;

    @Mock
    private com.railconnect.insight_service.ai.rag.KnowledgeBaseIngestionService ingestionService;

    @InjectMocks
    private InsightController insightController;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(insightController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void testProviderStatusEndpointExposesOnlyAvailability() throws Exception {
        when(aiChatService.getAvailability()).thenReturn(new AiAvailabilityDto(true, "AVAILABLE"));

        mockMvc.perform(get("/api/v1/ai/providers/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.available").value(true))
                .andExpect(jsonPath("$.data.status").value("AVAILABLE"))
                // Public response must not disclose provider or model identity.
                .andExpect(jsonPath("$.data.activeProvider").doesNotExist())
                .andExpect(jsonPath("$.data.activeModel").doesNotExist())
                .andExpect(jsonPath("$.data.geminiModel").doesNotExist())
                .andExpect(jsonPath("$.data.openaiModel").doesNotExist())
                .andExpect(jsonPath("$.data.priorityRule").doesNotExist())
                .andExpect(jsonPath("$.data.details").doesNotExist());
    }

    @Test
    void testPublicProviderStatusPayloadContainsNoInternalIdentifiers() throws Exception {
        when(aiChatService.getAvailability()).thenReturn(new AiAvailabilityDto(true, "AVAILABLE"));

        String body = mockMvc.perform(get("/api/v1/ai/providers/status"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // Guard against regressions that reintroduce internals into the public payload,
        // regardless of which field name carries them.
        for (String forbidden : new String[]{"gemini", "openai", "gpt-4o", "Qdrant", "Redis", "ChatClient", "Advisor"}) {
            assertFalse(body.toLowerCase().contains(forbidden.toLowerCase()),
                    "Public provider status must not mention '" + forbidden + "', but body was: " + body);
        }
    }

    @Test
    void testProviderDiagnosticsIsAnnotatedForOperatorRoles() throws Exception {
        // Standalone MockMvc does not apply the SecurityAuthorizationAspect, so this asserts the
        // declarative contract rather than the runtime denial. End-to-end denial is covered by
        // InsightAuthorizationIntegrationTest, which boots the real context.
        java.lang.reflect.Method m = InsightController.class
                .getMethod("getProviderDiagnostics", String.class, String.class);
        RequireRoles annotation = m.getAnnotation(RequireRoles.class);

        assertNotNull(annotation, "@RequireRoles must guard provider diagnostics");
        List<String> roles = List.of(annotation.value());
        assertTrue(roles.contains(SecurityConstants.ROLE_ADMIN), "expected ROLE_ADMIN, got " + roles);
        assertTrue(roles.contains(SecurityConstants.ROLE_OPERATOR), "expected ROLE_OPERATOR, got " + roles);
        assertFalse(roles.contains(SecurityConstants.ROLE_USER), "ROLE_USER must not reach diagnostics");
    }

    @Test
    void testProviderDiagnosticsReturnsDetailForOperator() throws Exception {
        AiProviderStatusDto statusDto = new AiProviderStatusDto(
                "GEMINI", "gemini-3.5-flash", true, true, "gemini-3.5-flash",
                true, true, "gpt-4o-mini", "Priority: Gemini > OpenAI > Fallback", Map.of()
        );
        when(aiChatService.getProviderStatus()).thenReturn(statusDto);

        mockMvc.perform(get("/api/v1/ai/providers/diagnostics")
                        .header(SecurityConstants.USER_ROLES_HEADER, SecurityConstants.ROLE_OPERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activeProvider").value("GEMINI"))
                .andExpect(jsonPath("$.data.activeModel").value("gemini-3.5-flash"));
    }

    @Test
    void testChatEndpoint() throws Exception {
        ChatRequest request = new ChatRequest("conv-1", "Check PNR 2849102847");
        ChatResponse response = new ChatResponse("conv-1", "PNR is confirmed.", Collections.singletonList("PnrStatusTool"));

        when(conciergeService.chat(eq("user-1"), any(ChatRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/ai/chat")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.reply").value("PNR is confirmed."))
                .andExpect(jsonPath("$.data.toolsExecuted[0]").value("PnrStatusTool"));
    }

    @Test
    void testDelayPredictionEndpoint() throws Exception {
        DelayPredictionResponse response = new DelayPredictionResponse("12951", "NDLS", "MMCT", 5, "LOW", 0.94, "On track");

        when(delayService.predictDelay("12951", "NDLS", "MMCT")).thenReturn(response);

        mockMvc.perform(get("/api/v1/ai/predict/delay")
                        .param("trainNumber", "12951")
                        .param("origin", "NDLS")
                        .param("destination", "MMCT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.delayRisk").value("LOW"));
    }

    @Test
    void testRecommendationsEndpoint() throws Exception {
        RecommendationDto dto = new RecommendationDto("train-1", "12951", "Rajdhani Express", "NDLS", "MMCT", 0.95, "Fastest transit");
        when(recommendationService.getRecommendationsForUser("user-1")).thenReturn(Collections.singletonList(dto));

        mockMvc.perform(get("/api/v1/ai/recommendations")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].trainNumber").value("12951"));
    }

    @Test
    void testGenerateRecommendationsEndpoint() throws Exception {
        RecommendationDto dto = new RecommendationDto("train-1", "12951", "Rajdhani Express", "NDLS", "MMCT", 0.96, "Top choice");
        when(recommendationService.generateRecommendationsForUser("user-1", "NDLS", "MMCT", "3A"))
                .thenReturn(List.of(dto));

        mockMvc.perform(post("/api/v1/ai/recommendations/generate")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1")
                        .param("origin", "NDLS")
                        .param("destination", "MMCT")
                        .param("travelClass", "3A"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].trainNumber").value("12951"));
    }

    @Test
    void testAiOperationalInsightsEndpoint() throws Exception {
        AiOperationalInsightDto insight = new AiOperationalInsightDto(
                "Network operates at 88% occupancy", List.of("Add coach to NDLS-MMCT"), 0.92, "NDLS-CNB"
        );
        when(analyticsService.getAiOperationalInsights()).thenReturn(insight);

        mockMvc.perform(get("/api/v1/ai/analytics/insights"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.summary").value("Network operates at 88% occupancy"))
                .andExpect(jsonPath("$.data.networkEfficiencyScore").value(0.92));
    }

    @Test
    void testReingestKnowledgeBaseEndpoint() throws Exception {
        when(ingestionService.ingestKnowledgeBase(true)).thenReturn(3);

        mockMvc.perform(post("/api/v1/ai/rag/reingest?force=true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.ingestedDocuments").value(3))
                .andExpect(jsonPath("$.data.status").value("SUCCESS"));

        // Immediate repeat must be rate-limited (429).
        mockMvc.perform(post("/api/v1/ai/rag/reingest?force=true"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void testReingestKnowledgeBaseIsRestrictedToAdminAndSystem() throws Exception {
        java.lang.reflect.Method m = InsightController.class
                .getMethod("reingestKnowledgeBase", boolean.class, String.class, String.class);
        RequireRoles annotation = m.getAnnotation(RequireRoles.class);

        assertNotNull(annotation, "@RequireRoles must guard rag reingest");
        List<String> roles = List.of(annotation.value());
        assertTrue(roles.contains(SecurityConstants.ROLE_ADMIN));
        assertTrue(roles.contains(SecurityConstants.ROLE_SYSTEM));
        assertFalse(roles.contains(SecurityConstants.ROLE_OPERATOR), "ROLE_OPERATOR must not be permitted to reingest");
    }

    @Test
    void testGetUserConversationsEndpoint() throws Exception {
        com.railconnect.insight_service.entity.ChatConversation conv =
                new com.railconnect.insight_service.entity.ChatConversation("conv-1", "user-1", "Train Schedule Inquiry");
        conv.setLastMessage("12951 arrives at 08:35.");
        conv.setMessageCount(2L);
        when(conciergeService.getUserConversations("user-1")).thenReturn(List.of(conv));

        mockMvc.perform(get("/api/v1/ai/conversations")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("conv-1"))
                .andExpect(jsonPath("$.data[0].title").value("Train Schedule Inquiry"))
                .andExpect(jsonPath("$.data[0].lastMessage").value("12951 arrives at 08:35."))
                .andExpect(jsonPath("$.data[0].messageCount").value(2))
                .andExpect(jsonPath("$.data[0].messages").doesNotExist());
    }

    @Test
    void testDeleteConversationEndpoint() throws Exception {
        mockMvc.perform(delete("/api/v1/ai/conversations/conv-1")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(conciergeService).deleteConversation("conv-1", "user-1");
    }

    @Test
    void testDeleteAllConversationsEndpoint() throws Exception {
        mockMvc.perform(delete("/api/v1/ai/conversations")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(conciergeService).deleteAllConversations("user-1");
    }

    @Test
    void testGetConversationMessagesEndpoint() throws Exception {
        com.railconnect.insight_service.entity.ChatConversation conv =
                new com.railconnect.insight_service.entity.ChatConversation("conv-1", "user-1", "Train Schedule Inquiry");
        com.railconnect.insight_service.entity.ChatMessage msg =
                new com.railconnect.insight_service.entity.ChatMessage("msg-1", conv, "USER", "When does 12951 arrive?", null);
        when(conciergeService.getConversationMessages("conv-1", "user-1")).thenReturn(List.of(msg));

        mockMvc.perform(get("/api/v1/ai/conversations/conv-1/messages")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("msg-1"))
                .andExpect(jsonPath("$.data[0].conversationId").value("conv-1"))
                .andExpect(jsonPath("$.data[0].content").value("When does 12951 arrive?"))
                .andExpect(jsonPath("$.data[0].conversation").doesNotExist());
    }

    @Test
    void testGetConversationMessagesPassesAuthenticatedUserToService() throws Exception {
        when(conciergeService.getConversationMessages("conv-1", "user-1")).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/ai/conversations/conv-1/messages")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1"))
                .andExpect(status().isOk());

        // The controller must forward the caller's identity so the service can enforce ownership.
        verify(conciergeService).getConversationMessages("conv-1", "user-1");
    }

    @Test
    void testGetConversationMessagesFallsBackToGuestIdentityWhenHeaderAbsent() throws Exception {
        when(conciergeService.getConversationMessages("conv-1", "guest-user")).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/ai/conversations/conv-1/messages"))
                .andExpect(status().isOk());

        verify(conciergeService).getConversationMessages("conv-1", "guest-user");
    }
}
