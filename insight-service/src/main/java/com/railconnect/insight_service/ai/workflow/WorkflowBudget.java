package com.railconnect.insight_service.ai.workflow;

import java.time.Duration;
import java.time.Instant;

/**
 * The budget a workflow execution runs under (T22 / Notion Feature 05).
 * <p>
 * Mutable and checked before every step, because a bound that is only checked at the end is not a
 * bound — by then the spend has already happened. Each check returns the specific limit that was hit,
 * so an abort is diagnosable rather than merely "stopped".
 */
public final class WorkflowBudget {

    private final int maxSteps;
    private final long deadlineMs;
    private final long tokenBudget;
    private final long costBudgetMicros;
    private final Instant startedAt;

    private int stepsTaken;
    private long tokensUsed;
    private long costUsedMicros;

    public WorkflowBudget(int maxSteps, long deadlineMs, long tokenBudget, long costBudgetMicros,
                          Instant startedAt) {
        this.maxSteps = maxSteps;
        this.deadlineMs = deadlineMs;
        this.tokenBudget = tokenBudget;
        this.costBudgetMicros = costBudgetMicros;
        this.startedAt = startedAt;
    }

    /**
     * Checks every bound before a step runs.
     *
     * @return the limit that would be exceeded, or empty when the step may proceed
     */
    public java.util.Optional<AbortReason> checkBeforeStep(Instant now) {
        // Step count first: it is the cheapest check and the one that catches a loop.
        if (stepsTaken >= maxSteps) {
            return java.util.Optional.of(AbortReason.STEP_LIMIT);
        }
        if (Duration.between(startedAt, now).toMillis() >= deadlineMs) {
            return java.util.Optional.of(AbortReason.DEADLINE);
        }
        if (tokensUsed >= tokenBudget) {
            return java.util.Optional.of(AbortReason.TOKEN_BUDGET);
        }
        if (costUsedMicros >= costBudgetMicros) {
            return java.util.Optional.of(AbortReason.COST_BUDGET);
        }
        return java.util.Optional.empty();
    }

    /** Records a completed step and its consumption. */
    public void recordStep(long tokens, long costMicros) {
        stepsTaken++;
        tokensUsed += Math.max(0, tokens);
        costUsedMicros += Math.max(0, costMicros);
    }

    public int stepsTaken() {
        return stepsTaken;
    }

    public long tokensUsed() {
        return tokensUsed;
    }

    public long costUsedMicros() {
        return costUsedMicros;
    }

    public int maxSteps() {
        return maxSteps;
    }

    public long deadlineMs() {
        return deadlineMs;
    }

    public long tokenBudget() {
        return tokenBudget;
    }

    public long costBudgetMicros() {
        return costBudgetMicros;
    }

    /** When the execution started, used to compute elapsed time against the deadline. */
    public Instant startedAt() {
        return startedAt;
    }

    /** Why an execution stopped before completing. */
    public enum AbortReason {
        STEP_LIMIT,
        DEADLINE,
        TOKEN_BUDGET,
        COST_BUDGET,
        /** A step tried to call a tool the workflow does not allow. */
        TOOL_NOT_ALLOWED
    }
}
