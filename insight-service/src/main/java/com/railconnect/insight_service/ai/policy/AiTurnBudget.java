package com.railconnect.insight_service.ai.policy;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Per-turn execution budget for an AI call.
 * <p>
 * Bounds the three things that can run away in a tool-calling turn: wall-clock deadline,
 * number of tool/step iterations, and accumulated token usage. A turn that exhausts its budget
 * stops and reports exhaustion rather than continuing to spend.
 * <p>
 * Not thread-safe by design: one instance belongs to one turn and is never shared.
 */
public final class AiTurnBudget {

    private final Duration deadline;
    private final int maxSteps;
    private final int maxTokens;
    private final Instant startedAt;
    private final AtomicInteger steps = new AtomicInteger();
    private final AtomicInteger tokens = new AtomicInteger();
    private volatile String exhaustedReason;

    public AiTurnBudget(Duration deadline, int maxSteps, int maxTokens) {
        this.deadline = deadline != null ? deadline : Duration.ofSeconds(30);
        this.maxSteps = maxSteps > 0 ? maxSteps : 5;
        this.maxTokens = maxTokens > 0 ? maxTokens : 8000;
        this.startedAt = Instant.now();
    }

    /** Records one tool/step execution and reports whether the turn may continue. */
    public boolean recordStep() {
        int used = steps.incrementAndGet();
        if (used > maxSteps) {
            exhaustedReason = "step budget exhausted (" + maxSteps + ")";
            return false;
        }
        return true;
    }

    /** Records token usage and reports whether the turn may continue. */
    public boolean recordTokens(int used) {
        int total = tokens.addAndGet(Math.max(used, 0));
        if (total > maxTokens) {
            exhaustedReason = "token budget exhausted (" + maxTokens + ")";
            return false;
        }
        return true;
    }

    /** @return true when the wall-clock deadline has passed. */
    public boolean isExpired() {
        if (Instant.now().isAfter(startedAt.plus(deadline))) {
            exhaustedReason = "deadline exceeded (" + deadline.toSeconds() + "s)";
            return true;
        }
        return false;
    }

    /** @return true when any budget dimension is exhausted. */
    public boolean isExhausted() {
        return isExpired() || steps.get() > maxSteps || tokens.get() > maxTokens;
    }

    /** @return the first reason the budget was exhausted, or null when it was not. */
    public String exhaustedReason() {
        if (exhaustedReason == null && isExpired()) {
            return exhaustedReason;
        }
        return exhaustedReason;
    }

    public int stepsUsed() {
        return steps.get();
    }

    public int tokensUsed() {
        return tokens.get();
    }

    public Duration deadline() {
        return deadline;
    }

    public int maxSteps() {
        return maxSteps;
    }

    public int maxTokens() {
        return maxTokens;
    }
}
