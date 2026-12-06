package com.railconnect.insight_service.ai.tools;

import com.railconnect.insight_service.ai.policy.AiIntent;
import com.railconnect.insight_service.ai.policy.AiTurnBudget;
import org.springframework.stereotype.Component;

/**
 * Holds the authenticated subject and the classified intent for the duration of a single
 * concierge turn, so that singleton {@code @Tool} beans can apply ownership checks and enforce
 * the per-intent tool allowlist.
 * <p>
 * Tools are Spring singletons shared across requests, but AI tool-calling happens
 * synchronously on the request thread, so a {@link ThreadLocal} is the correct scope —
 * the same approach already used by {@link ToolInvocationTracker}. The value must always
 * be cleared in a {@code finally} block by the code that set it.
 */
@Component
public class ToolCallerContext {

    private static final ThreadLocal<String> CALLER = new ThreadLocal<>();
    private static final ThreadLocal<AiIntent> INTENT = new ThreadLocal<>();
    private static final ThreadLocal<AiTurnBudget> BUDGET = new ThreadLocal<>();

    /** Binds the caller for the current thread. A null or blank subject is treated as anonymous. */
    public void setCaller(String userId) {
        if (userId == null || userId.isBlank()) {
            CALLER.remove();
        } else {
            CALLER.set(userId);
        }
    }

    /** @return the authenticated subject, or {@code null} when the turn is anonymous. */
    public String getCaller() {
        return CALLER.get();
    }

    /**
     * Binds the classified intent for the current thread so tools can verify they were permitted.
     * A null intent is treated as {@link AiIntent#OUT_OF_SCOPE}, which permits no tool.
     */
    public void setIntent(AiIntent intent) {
        if (intent == null) {
            INTENT.remove();
        } else {
            INTENT.set(intent);
        }
    }

    /** @return the turn's intent, or {@code OUT_OF_SCOPE} when unbound. */
    public AiIntent getIntent() {
        AiIntent intent = INTENT.get();
        return intent != null ? intent : AiIntent.OUT_OF_SCOPE;
    }

    /**
     * Binds the turn's execution budget so tools can charge each invocation against it. A null
     * budget means unbounded (used by tests and non-concierge callers).
     */
    public void setBudget(AiTurnBudget budget) {
        if (budget == null) {
            BUDGET.remove();
        } else {
            BUDGET.set(budget);
        }
    }

    /** @return the turn's budget, or {@code null} when unbounded. */
    public AiTurnBudget getBudget() {
        return BUDGET.get();
    }

    public void clear() {
        CALLER.remove();
        INTENT.remove();
        BUDGET.remove();
    }
}
