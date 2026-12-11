package com.railconnect.insight_service.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Centralized RailConnect AI feature flags and provider selection configuration.
 * <p>
 * Provider precedence (see {@code ai.AiChatService}):
 * <ul>
 *     <li>Gemini enabled + OpenAI enabled -&gt; Gemini only</li>
 *     <li>Gemini enabled only -&gt; Gemini</li>
 *     <li>OpenAI enabled only -&gt; OpenAI</li>
 *     <li>Neither enabled -&gt; AI features fail gracefully</li>
 * </ul>
 */
@Component
@ConfigurationProperties(prefix = "railconnect.ai")
public class AiProperties {

    private final Providers providers = new Providers();
    private final Features features = new Features();
    private final Clients clients = new Clients();

    /**
     * Master switch for all model-backed AI (T28).
     * <p>
     * Previously the only switches were per-provider ({@code providers.openai.enabled}) and
     * per-feature. During a provider-wide incident — an outage, a billing stop, a runaway cost —
     * an operator had to disable every feature individually, and would miss any added since. This is
     * the single lever: off means no model is called, whatever the per-feature flags say.
     * <p>
     * It deliberately does <b>not</b> gate deterministic logic. Ranking, filtering, eligibility and
     * safety validation are pure Java and must keep working when the model is unavailable — that is
     * the blueprint's rule that AI is advisory and never decides operational truth.
     */
    private boolean enabled = true;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Providers getProviders() {
        return providers;
    }

    public Features getFeatures() {
        return features;
    }

    public Clients getClients() {
        return clients;
    }

    public static class Providers {
        private final Provider openai = new Provider();
        private final Provider gemini = new Provider();

        public Provider getOpenai() {
            return openai;
        }

        public Provider getGemini() {
            return gemini;
        }
    }

    public static class Provider {
        private boolean enabled = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    /** Feature toggles for individual AI capabilities, centralized in one place. */
    public static class Features {
        private boolean recommendationsEnabled = true;
        private boolean conciergeEnabled = true;
        private boolean operationalInsightsEnabled = true;
        private boolean predictionsEnabled = true;
        private boolean ragEnabled = true;
        private boolean ragReingestOnStartup = false;
        private boolean semanticCacheEnabled = true;

        public boolean isRecommendationsEnabled() {
            return recommendationsEnabled;
        }

        public void setRecommendationsEnabled(boolean recommendationsEnabled) {
            this.recommendationsEnabled = recommendationsEnabled;
        }

        public boolean isConciergeEnabled() {
            return conciergeEnabled;
        }

        public void setConciergeEnabled(boolean conciergeEnabled) {
            this.conciergeEnabled = conciergeEnabled;
        }

        public boolean isOperationalInsightsEnabled() {
            return operationalInsightsEnabled;
        }

        public void setOperationalInsightsEnabled(boolean operationalInsightsEnabled) {
            this.operationalInsightsEnabled = operationalInsightsEnabled;
        }

        public boolean isPredictionsEnabled() {
            return predictionsEnabled;
        }

        public void setPredictionsEnabled(boolean predictionsEnabled) {
            this.predictionsEnabled = predictionsEnabled;
        }

        public boolean isRagEnabled() {
            return ragEnabled;
        }

        public void setRagEnabled(boolean ragEnabled) {
            this.ragEnabled = ragEnabled;
        }

        public boolean isRagReingestOnStartup() {
            return ragReingestOnStartup;
        }

        public void setRagReingestOnStartup(boolean ragReingestOnStartup) {
            this.ragReingestOnStartup = ragReingestOnStartup;
        }

        public boolean isSemanticCacheEnabled() {
            return semanticCacheEnabled;
        }

        public void setSemanticCacheEnabled(boolean semanticCacheEnabled) {
            this.semanticCacheEnabled = semanticCacheEnabled;
        }
    }

    /** Base URLs for sibling RailConnect services consumed via AI tool-calling. */
    public static class Clients {
        private String trainCatalogServiceUrl = "http://localhost:4002";
        private String bookingServiceUrl = "http://localhost:4003";

        public String getTrainCatalogServiceUrl() {
            return trainCatalogServiceUrl;
        }

        public void setTrainCatalogServiceUrl(String trainCatalogServiceUrl) {
            this.trainCatalogServiceUrl = trainCatalogServiceUrl;
        }

        public String getBookingServiceUrl() {
            return bookingServiceUrl;
        }

        public void setBookingServiceUrl(String bookingServiceUrl) {
            this.bookingServiceUrl = bookingServiceUrl;
        }
    }
}
