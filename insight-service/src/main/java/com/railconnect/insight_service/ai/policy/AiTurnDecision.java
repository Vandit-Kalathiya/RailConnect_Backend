package com.railconnect.insight_service.ai.policy;

/**
 * The policy verdict for one AI turn.
 * <p>
 * A refused decision carries no tools and no budget: the caller must not make a model call at all,
 * which is what makes an out-of-scope turn cost zero tool and zero RAG invocations.
 */
public final class AiTurnDecision {

    public enum RefusalReason {
        /** The request does not map to a supported capability. */
        OUT_OF_SCOPE,
        /** The concierge feature flag is off. */
        FEATURE_DISABLED
    }

    private final boolean allowed;
    private final AiIntent intent;
    private final Object[] tools;
    private final AiTurnBudget budget;
    private final String refusalMessage;
    private final RefusalReason refusalReason;

    private AiTurnDecision(boolean allowed, AiIntent intent, Object[] tools, AiTurnBudget budget,
                           String refusalMessage, RefusalReason refusalReason) {
        this.allowed = allowed;
        this.intent = intent;
        this.tools = tools != null ? tools.clone() : new Object[0];
        this.budget = budget;
        this.refusalMessage = refusalMessage;
        this.refusalReason = refusalReason;
    }

    static AiTurnDecision allowed(AiIntent intent, Object[] tools, AiTurnBudget budget) {
        return new AiTurnDecision(true, intent, tools, budget, null, null);
    }

    static AiTurnDecision refused(AiIntent intent, String message, RefusalReason reason) {
        return new AiTurnDecision(false, intent, new Object[0], null, message, reason);
    }

    public boolean isAllowed() {
        return allowed;
    }

    public AiIntent intent() {
        return intent;
    }

    /** Tool beans to attach; empty for a refused turn. */
    public Object[] tools() {
        return tools.clone();
    }

    /** Budget for an allowed turn; null when refused. */
    public AiTurnBudget budget() {
        return budget;
    }

    /** Structured refusal text to return to the user; null when allowed. */
    public String refusalMessage() {
        return refusalMessage;
    }

    public RefusalReason refusalReason() {
        return refusalReason;
    }
}
