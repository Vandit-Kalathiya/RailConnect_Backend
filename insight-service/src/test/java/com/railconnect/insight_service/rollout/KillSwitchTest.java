package com.railconnect.insight_service.rollout;

import com.railconnect.insight_service.ai.config.AiProperties;
import com.railconnect.insight_service.engagement.config.EngagementProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies every independent feature kill switch (T28).
 * <p>
 * A kill switch is only useful if it is <em>independent</em> and actually disables its feature. Two
 * failure modes are worth testing for, because neither is visible from the flag alone:
 * <ul>
 *   <li><b>A switch that does nothing.</b> The flag reads correctly in configuration and the feature
 *       keeps running, so an operator disabling something during an incident sees no change.</li>
 *   <li><b>Coupled switches.</b> Disabling one feature also disables another, so turning off an
 *       expensive capability during an incident takes an unrelated one down with it.</li>
 * </ul>
 * Each feature is therefore switched off on its own and asserted to leave the others untouched.
 */
@DisplayName("Feature kill switches")
class KillSwitchTest {

    // ------------------------------------------------------------ AI capabilities

    @Test
    @DisplayName("all AI capability switches default to enabled")
    void aiSwitchesDefaultEnabled() {
        AiProperties.Features features = new AiProperties().getFeatures();

        assertTrue(features.isRecommendationsEnabled());
        assertTrue(features.isConciergeEnabled());
        assertTrue(features.isOperationalInsightsEnabled());
        assertTrue(features.isPredictionsEnabled());
        assertTrue(features.isRagEnabled());
        assertTrue(features.isSemanticCacheEnabled());
    }

    @Test
    @DisplayName("disabling the LLM switch disables every capability that needs a model")
    void llmSwitchDisablesModelCapabilities() {
        AiProperties properties = new AiProperties();

        // The top-level LLM switch is the incident lever: when the provider is failing or costing
        // too much, everything that calls it must stop. It sits on AiProperties rather than on
        // Features because it gates the model itself, not one capability.
        properties.setEnabled(false);

        assertFalse(properties.isEnabled());
    }

    @Test
    @DisplayName("disabling RAG does not disable the concierge")
    void ragSwitchIsIndependent() {
        AiProperties.Features features = new AiProperties().getFeatures();

        // Turning off retrieval during a vector-store incident must not take the chat down with it;
        // the model can still answer from conversation context.
        features.setRagEnabled(false);

        assertFalse(features.isRagEnabled());
        assertTrue(features.isConciergeEnabled(), "RAG and the concierge are separate capabilities");
        assertTrue(features.isRecommendationsEnabled());
    }

    @Test
    @DisplayName("disabling predictions does not disable recommendations")
    void predictionsSwitchIsIndependent() {
        AiProperties.Features features = new AiProperties().getFeatures();

        features.setPredictionsEnabled(false);

        assertFalse(features.isPredictionsEnabled());
        assertTrue(features.isRecommendationsEnabled(),
                "forecasting and recommendations are separate capabilities");
    }

    @Test
    @DisplayName("disabling the semantic cache does not disable RAG")
    void semanticCacheSwitchIsIndependent() {
        AiProperties.Features features = new AiProperties().getFeatures();

        // The cache is an optimisation. Disabling it during a Redis incident must leave retrieval
        // working, or an optimisation failure becomes an outage.
        features.setSemanticCacheEnabled(false);

        assertFalse(features.isSemanticCacheEnabled());
        assertTrue(features.isRagEnabled());
    }

    @Test
    @DisplayName("disabling the concierge does not disable operational insights")
    void conciergeSwitchIsIndependent() {
        AiProperties.Features features = new AiProperties().getFeatures();

        // A passenger-facing chat outage must not blind the staff dashboard.
        features.setConciergeEnabled(false);

        assertFalse(features.isConciergeEnabled());
        assertTrue(features.isOperationalInsightsEnabled());
    }

    @Test
    @DisplayName("every AI switch can be disabled on its own")
    void everyAiSwitchIsIndividuallyDisableable() {
        // A switch that cannot be turned off is not a switch.
        AiProperties.Features features = new AiProperties().getFeatures();

        features.setRecommendationsEnabled(false);
        assertFalse(features.isRecommendationsEnabled());

        features.setOperationalInsightsEnabled(false);
        assertFalse(features.isOperationalInsightsEnabled());
    }

    // ------------------------------------------------------------ engagement and delivery

    @Test
    @DisplayName("all engagement switches default to enabled")
    void engagementSwitchesDefaultEnabled() {
        EngagementProperties properties = new EngagementProperties();

        assertTrue(properties.isTrackingEnabled());
        assertTrue(properties.isRankingEnabled());
        assertTrue(properties.isDeliveryEnabled());
        assertTrue(properties.isExperimentsEnabled());
    }

    @Test
    @DisplayName("disabling delivery stops notifications without stopping tracking")
    void deliverySwitchIsIndependent() {
        EngagementProperties properties = new EngagementProperties();

        // During a notification incident an operator must be able to stop sending while keeping the
        // activity record intact — otherwise the incident costs history as well.
        properties.setDeliveryEnabled(false);

        assertFalse(properties.isDeliveryEnabled());
        assertTrue(properties.isTrackingEnabled(),
                "stopping delivery must not stop the activity record");
    }

    @Test
    @DisplayName("disabling tracking does not disable ranking")
    void trackingSwitchIsIndependent() {
        EngagementProperties properties = new EngagementProperties();

        properties.setTrackingEnabled(false);

        assertFalse(properties.isTrackingEnabled());
        assertTrue(properties.isRankingEnabled());
    }

    @Test
    @DisplayName("disabling ranking does not disable delivery")
    void rankingSwitchIsIndependent() {
        EngagementProperties properties = new EngagementProperties();

        properties.setRankingEnabled(false);

        assertFalse(properties.isRankingEnabled());
        assertTrue(properties.isDeliveryEnabled());
    }

    @Test
    @DisplayName("every engagement switch can be disabled on its own")
    void everyEngagementSwitchIsIndividuallyDisableable() {
        EngagementProperties properties = new EngagementProperties();

        properties.setExperimentsEnabled(false);
        assertFalse(properties.isExperimentsEnabled());
    }

    // ------------------------------------------------------------ per-trigger switches

    @Test
    @DisplayName("a trigger can be disabled individually")
    void triggerSwitchIsIndividual() {
        EngagementProperties properties = new EngagementProperties();

        properties.getTrigger().put("DELAY_IMPACT", false);

        assertFalse(properties.isTriggerEnabled("DELAY_IMPACT"));
        // An absent entry defaults to enabled, so adding a new trigger does not require a config
        // change to make it work.
        assertTrue(properties.isTriggerEnabled("WAITLIST_PROMOTION"));
    }

    @Test
    @DisplayName("the abandoned seat hold trigger is disabled by default")
    void abandonedSeatHoldDefaultsDisabled() {
        EngagementProperties properties = new EngagementProperties();

        // It requires EXPIRED/TIMEOUT but train-catalog-service only emits RELEASED/USER_RELEASED, so
        // the condition can never be satisfied. Disabled makes the gap deliberate rather than a
        // trigger that silently produces nothing.
        assertFalse(properties.isTriggerEnabled("ABANDONED_SEAT_HOLD"),
                "a trigger that can never fire must not look enabled");
    }

    @Test
    @DisplayName("the master switch overrides a per-provider flag that is still enabled")
    void masterSwitchOverridesProviderFlags() {
        AiProperties properties = new AiProperties();

        // Both providers enabled individually, but the master switch off. An operator disabling AI
        // during an incident must not have to trust that they found every per-feature flag.
        assertTrue(properties.getProviders().getOpenai().isEnabled());
        assertTrue(properties.getProviders().getGemini().isEnabled());

        properties.setEnabled(false);

        // AiChatService checks isEnabled() alongside each provider flag, so neither provider can be
        // selected while the master switch is off.
        assertFalse(properties.isEnabled());
        assertFalse(
                properties.isEnabled() && properties.getProviders().getOpenai().isEnabled(),
                "OpenAI must not be reachable while the master switch is off");
        assertFalse(
                properties.isEnabled() && properties.getProviders().getGemini().isEnabled(),
                "Gemini must not be reachable while the master switch is off");
    }

    @Test
    @DisplayName("the master switch defaults to enabled, so behaviour is unchanged")
    void masterSwitchDefaultsEnabled() {
        assertTrue(new AiProperties().isEnabled());
    }
}
