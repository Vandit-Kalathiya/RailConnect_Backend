package com.railconnect.insight_service.controller;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.UserContext;
import com.railconnect.common.filter.UserContextFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end MockMvc integration tests through {@link UserContextFilter},
 * {@code SecurityAuthorizationAspect}, and {@code GlobalExceptionHandler}, verifying that
 * public probes stay sanitized and {@code @RequireRoles} endpoints fail closed at HTTP level.
 */
@SpringBootTest
@ActiveProfiles("test")
class InsightAuthorizationIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserContextFilter userContextFilter;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(userContextFilter)
                .build();
    }

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    void publicProviderStatusExposesOnlyMinimalAvailability() throws Exception {
        String body = mockMvc.perform(get("/api/v1/ai/providers/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.available").isBoolean())
                .andExpect(jsonPath("$.data.status").isString())
                .andExpect(jsonPath("$.data.activeProvider").doesNotExist())
                .andExpect(jsonPath("$.data.activeModel").doesNotExist())
                .andExpect(jsonPath("$.data.geminiModel").doesNotExist())
                .andExpect(jsonPath("$.data.openaiModel").doesNotExist())
                .andExpect(jsonPath("$.data.priorityRule").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        for (String forbidden : new String[]{"gemini", "openai", "gpt-4o", "qdrant", "redis", "chatclient", "advisor"}) {
            assertFalse(body.toLowerCase().contains(forbidden),
                    "Public provider status must not leak '" + forbidden + "'");
        }
    }

    @Test
    void providerDiagnosticsRejectsAnonymousWith401() throws Exception {
        mockMvc.perform(get("/api/v1/ai/providers/diagnostics"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void providerDiagnosticsRejectsPassengerRoleWith403() throws Exception {
        mockMvc.perform(get("/api/v1/ai/providers/diagnostics")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1")
                        .header(SecurityConstants.USER_ROLES_HEADER, SecurityConstants.ROLE_USER))
                .andExpect(status().isForbidden());
    }

    @Test
    void providerDiagnosticsAllowsOperatorAndAdmin() throws Exception {
        mockMvc.perform(get("/api/v1/ai/providers/diagnostics")
                        .header(SecurityConstants.USER_ID_HEADER, "op-1")
                        .header(SecurityConstants.USER_ROLES_HEADER, SecurityConstants.ROLE_OPERATOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.activeProvider").exists());

        mockMvc.perform(get("/api/v1/ai/providers/diagnostics")
                        .header(SecurityConstants.USER_ID_HEADER, "admin-1")
                        .header(SecurityConstants.USER_ROLES_HEADER, SecurityConstants.ROLE_ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void existingRoleProtectedEndpointsEnforceRolesAtRuntime() throws Exception {
        mockMvc.perform(get("/api/v1/ai/analytics/dashboard")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1")
                        .header(SecurityConstants.USER_ROLES_HEADER, SecurityConstants.ROLE_USER))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/ai/analytics/dashboard")
                        .header(SecurityConstants.USER_ID_HEADER, "analyst-1")
                        .header(SecurityConstants.USER_ROLES_HEADER, SecurityConstants.ROLE_ANALYST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/v1/ai/analytics/insights")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1")
                        .header(SecurityConstants.USER_ROLES_HEADER, SecurityConstants.ROLE_USER))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/ai/rag/reingest")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1")
                        .header(SecurityConstants.USER_ROLES_HEADER, SecurityConstants.ROLE_USER))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/ai/rag/reingest")
                        .header(SecurityConstants.USER_ID_HEADER, "op-1")
                        .header(SecurityConstants.USER_ROLES_HEADER, SecurityConstants.ROLE_OPERATOR))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/ai/rag/reingest")
                        .header(SecurityConstants.USER_ID_HEADER, "svc-1")
                        .header(SecurityConstants.USER_ROLES_HEADER, SecurityConstants.ROLE_SYSTEM))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // Subsequent immediate admin request passes @RequireRoles (not 403) and hits cooldown rate limit (429).
        mockMvc.perform(post("/api/v1/ai/rag/reingest")
                        .header(SecurityConstants.USER_ID_HEADER, "admin-1")
                        .header(SecurityConstants.USER_ROLES_HEADER, SecurityConstants.ROLE_ADMIN))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void actuatorHealthDoesNotExposeComponentDetailsByDefault() throws Exception {
        // In test env without live Redis/Qdrant, health may be 200 (UP) or 503 (DOWN),
        // but must never leak component details when show-details=never.
        mockMvc.perform(get("/actuator/health"))
                .andExpect(result -> {
                    int status = result.getResponse().getStatus();
                    if (status != 200 && status != 503) {
                        throw new AssertionError("Expected 200 or 503 from /actuator/health, got " + status);
                    }
                })
                .andExpect(jsonPath("$.status").exists())
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist());
    }
}
