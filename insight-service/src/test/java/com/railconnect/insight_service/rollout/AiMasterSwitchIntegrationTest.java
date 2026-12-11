package com.railconnect.insight_service.rollout;

import com.railconnect.insight_service.ai.AiChatService;
import com.railconnect.insight_service.ai.config.AiProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the AI master kill switch in a running service context (T28).
 * <p>
 * The gap this closes: {@code AI_ENABLED} was unit-tested by constructing {@code AiProperties}
 * directly, which proves the setter works but not that the flag is <em>bound</em> from configuration
 * or that the service honours it. A property that never reaches the bean is a switch that does
 * nothing, and an operator would discover that during the incident they were trying to mitigate.
 * <p>
 * The property is set here and asserted to have taken effect on the real bean, so the whole path —
 * {@code application.yml} placeholder, relaxed binding, and the availability decision — is covered.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "railconnect.ai.enabled=false",
        // Both providers individually enabled, so the assertion proves the master switch is what
        // suppresses them rather than a provider flag.
        "railconnect.ai.providers.openai.enabled=true",
        "railconnect.ai.providers.gemini.enabled=true"
})
@DisplayName("AI master kill switch")
class AiMasterSwitchIntegrationTest {

    @Autowired
    private AiProperties aiProperties;

    @Autowired
    private AiChatService aiChatService;

    @Test
    @DisplayName("the switch is bound from configuration")
    void switchIsBoundFromConfiguration() {
        // If this fails, the property never reached the bean and the switch is inert.
        assertFalse(aiProperties.isEnabled(),
                "railconnect.ai.enabled=false must bind to AiProperties.enabled");
    }

    @Test
    @DisplayName("provider flags stay enabled, so the master switch is what suppresses AI")
    void providerFlagsRemainEnabled() {
        // Proves the master switch is the operative control, not a provider flag set alongside it.
        assertTrue(aiProperties.getProviders().getOpenai().isEnabled());
        assertTrue(aiProperties.getProviders().getGemini().isEnabled());
    }

    @Test
    @DisplayName("the service reports AI as unavailable while the master switch is off")
    void serviceReportsUnavailable() {
        var availability = aiChatService.getAvailability();

        // This is what an operator checks during an incident: the switch must change the reported
        // state, not merely the configuration.
        assertFalse(availability.isAvailable(),
                "AI must report unavailable while the master switch is off");
    }

    @Test
    @DisplayName("deterministic logic keeps working with AI disabled")
    void deterministicLogicIsUnaffected() {
        // The blueprint's rule: AI is advisory and never decides operational truth. Ranking,
        // eligibility and safety validation are pure Java and must run regardless of this switch.
        var ranker = new com.railconnect.insight_service.alternative.AlternativeRanker();
        var option = ranker.toOption("12951", "Rajdhani", "NDLS", "MMCT",
                java.time.Instant.parse("2026-12-20T14:00:00Z"),
                java.time.Instant.parse("2026-12-20T19:00:00Z"),
                0L, 0, "3A", new java.math.BigDecimal("1500"), "AVAILABLE", 10,
                java.time.Instant.now(), java.time.Instant.now().plusSeconds(600));

        assertTrue(option.score() > 0, "ranking must work with AI disabled");
        assertTrue(option.isConfirmed(), "availability logic must work with AI disabled");
    }
}
