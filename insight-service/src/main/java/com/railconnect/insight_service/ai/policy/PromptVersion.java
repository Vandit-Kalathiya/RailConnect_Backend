package com.railconnect.insight_service.ai.policy;

/**
 * Registry of the system prompts and tool schemas the AI features depend on.
 * <p>
 * Prompts are behaviour: changing one changes what the model does, in ways a code review of the diff
 * will not reveal. Versioning them explicitly means an evaluation result can be tied to the exact
 * prompt that produced it, and a regression can be attributed to a prompt change rather than
 * discovered as an unexplained quality drop.
 * <p>
 * The version is a deliberate, reviewed value — <b>bump it whenever the text changes</b>, because an
 * unchanged version on changed text makes every stored evaluation result misleading.
 */
public final class PromptVersion {

    /** Conversational concierge system prompt. */
    public static final String CONCIERGE = "concierge@1.0.0";

    /** Recommendation ranking prompt. */
    public static final String RECOMMENDATIONS = "recommendations@1.0.0";

    /** Operational insight prompt. */
    public static final String OPERATIONAL_INSIGHTS = "operational-insights@1.0.0";

    /** Delay prediction narrative prompt. */
    public static final String DELAY_PREDICTION = "delay-prediction@1.0.0";

    /** Pricing pressure prompt. */
    public static final String PRICING_PREDICTION = "pricing-prediction@1.0.0";

    /** Version of the tool schemas exposed to the model. */
    public static final String TOOL_SCHEMA = "tools@1.0.0";

    /** Version of the untrusted-data directive appended when RAG content is supplied. */
    public static final String RAG_TRUST_DIRECTIVE = "rag-trust@1.0.0";

    private PromptVersion() {
    }

    /**
     * @return every registered prompt version, for the evaluation report and the version surface.
     */
    public static java.util.Map<String, String> all() {
        return java.util.Map.of(
                "concierge", CONCIERGE,
                "recommendations", RECOMMENDATIONS,
                "operationalInsights", OPERATIONAL_INSIGHTS,
                "delayPrediction", DELAY_PREDICTION,
                "pricingPrediction", PRICING_PREDICTION,
                "toolSchema", TOOL_SCHEMA,
                "ragTrustDirective", RAG_TRUST_DIRECTIVE);
    }
}
