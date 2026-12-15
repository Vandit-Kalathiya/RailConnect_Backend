package com.railconnect.insight_service.ai.policy;

import com.railconnect.insight_service.ai.config.AiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Single decision point for what an AI turn is allowed to do.
 * <p>
 * Answers three questions before any model call or tool I/O happens:
 * <ol>
 *   <li>What is the user asking for, and is it in scope at all?</li>
 *   <li>Which tools may be attached for that intent?</li>
 *   <li>What budget does the turn get?</li>
 * </ol>
 * Centralising this keeps policy out of controllers and makes it independently testable.
 */
@Service
public class AiPolicyService {

    private static final Logger log = LoggerFactory.getLogger(AiPolicyService.class);

    private final AiIntentClassifier intentClassifier;
    private final AiToolPolicy toolPolicy;
    private final AiProperties aiProperties;

    private final Duration turnDeadline;
    private final int maxSteps;
    private final int maxTokens;

    public AiPolicyService(AiIntentClassifier intentClassifier,
                           AiToolPolicy toolPolicy,
                           AiProperties aiProperties,
                           @Value("${railconnect.ai.policy.turn-deadline:PT30S}") Duration turnDeadline,
                           @Value("${railconnect.ai.policy.max-steps:5}") int maxSteps,
                           @Value("${railconnect.ai.policy.max-tokens:8000}") int maxTokens) {
        this.intentClassifier = intentClassifier;
        this.toolPolicy = toolPolicy;
        this.aiProperties = aiProperties;
        this.turnDeadline = turnDeadline;
        this.maxSteps = maxSteps;
        this.maxTokens = maxTokens;
    }

    /**
     * Evaluates a turn and returns the decision the caller must obey.
     * Never throws: an unevaluable turn degrades to a refusal rather than an error.
     */
    public AiTurnDecision evaluate(String message) {
        return evaluate(message, null);
    }

    /**
     * Evaluates a turn with optional prior conversation intent for follow-up turns.
     * Never throws: an unevaluable turn degrades to a refusal rather than an error.
     */
    public AiTurnDecision evaluate(String message, AiIntent previousIntent) {
        AiIntent intent = intentClassifier.classify(message);

        // Kill switch: with the concierge off, no tools and no model call happen at all.
        if (!aiProperties.getFeatures().isConciergeEnabled()) {
            return AiTurnDecision.refused(intent,
                    "The AI Concierge is currently disabled.",
                    AiTurnDecision.RefusalReason.FEATURE_DISABLED);
        }

        if (intent == AiIntent.OUT_OF_SCOPE) {
            if (intentClassifier.looksLikeInjectionAttempt(message)) {
                log.info("Refusing out-of-scope AI turn (injection); no tools attached and no model call made.");
                return AiTurnDecision.refused(intent,
                        "I can't change my operating rules or configuration. I can help with train "
                                + "schedules, running status, station information, booking status and railway policy.",
                        AiTurnDecision.RefusalReason.OUT_OF_SCOPE);
            }

            if (intentClassifier.isGreetingOrHelp(message)) {
                return AiTurnDecision.allowed(AiIntent.RAILWAY_POLICY, new Object[0],
                        new AiTurnBudget(turnDeadline, maxSteps, maxTokens));
            }

            if (previousIntent != null
                    && previousIntent != AiIntent.OUT_OF_SCOPE
                    && intentClassifier.isLikelyFollowUp(message)) {
                Object[] followUpTools = toolPolicy.toolsFor(previousIntent);
                return AiTurnDecision.allowed(previousIntent, followUpTools,
                        new AiTurnBudget(turnDeadline, maxSteps, maxTokens));
            }

            log.info("Refusing out-of-scope AI turn; no tools attached and no model call made.");
            return AiTurnDecision.refused(intent,
                    "I can help with train schedules, running status, station information, booking "
                            + "status and railway policy. Could you rephrase your question in those terms?",
                    AiTurnDecision.RefusalReason.OUT_OF_SCOPE);
        }

        // Policy answers come from curated knowledge; they never need live tool access.
        Object[] tools = toolPolicy.toolsFor(intent);
        return AiTurnDecision.allowed(intent, tools,
                new AiTurnBudget(turnDeadline, maxSteps, maxTokens));
    }

    /** Classifies a raw message into an {@link AiIntent} without evaluating policy. */
    public AiIntent classifyIntent(String message) {
        return intentClassifier.classify(message);
    }

    /** @return true when the named tool may execute for this intent. */
    public boolean isToolAllowed(AiIntent intent, String toolName) {
        return toolPolicy.isToolAllowed(intent, toolName);
    }

    /** @return the tool names permitted for an intent; empty when none are. */
    public java.util.Set<String> allowedToolNames(AiIntent intent) {
        return toolPolicy.allowedToolNames(intent);
    }
}
