package com.railconnect.insight_service.ai.workflow;

import java.time.Instant;
import java.util.List;

/**
 * The outcome of one workflow run (T22 / Notion Feature 05).
 * <p>
 * {@code ABORTED} is deliberately distinct from {@code FAILED}. An abort means a bound stopped the
 * run deliberately — the workflow worked, and stopping was the correct behaviour. A failure means
 * something broke. Collapsing the two would make a correctly-bounded run look like a defect and hide
 * a real one.
 */
public record WorkflowExecution(
        String workflowId,
        String definitionVersion,
        Status status,
        WorkflowBudget.AbortReason abortReason,
        List<StepOutcome> steps,
        int stepsTaken,
        long tokensUsed,
        long costUsedMicros,
        String message,
        Instant startedAt,
        Instant finishedAt) {

    /** How a run ended. */
    public enum Status {
        /** Every step completed. */
        COMPLETED,
        /** A bound stopped the run. The workflow behaved correctly. */
        ABORTED,
        /** A step failed. */
        FAILED,
        /** The workflow is not approved for execution. */
        REFUSED
    }

    /** One step's result, for the audit record. */
    public record StepOutcome(int index, String name, String outcome, String detail) {
    }

    static WorkflowExecution completed(WorkflowDefinition definition, List<StepOutcome> steps,
                                       WorkflowBudget budget, Instant finishedAt) {
        return new WorkflowExecution(definition.workflowId(), definition.version(), Status.COMPLETED,
                null, List.copyOf(steps), budget.stepsTaken(), budget.tokensUsed(),
                budget.costUsedMicros(), null, budget.startedAt(), finishedAt);
    }

    static WorkflowExecution aborted(WorkflowDefinition definition, List<StepOutcome> steps,
                                     WorkflowBudget.AbortReason reason, WorkflowBudget budget,
                                     Instant finishedAt) {
        return new WorkflowExecution(definition.workflowId(), definition.version(), Status.ABORTED,
                reason, List.copyOf(steps), budget.stepsTaken(), budget.tokensUsed(),
                budget.costUsedMicros(), describe(reason), budget.startedAt(), finishedAt);
    }

    static WorkflowExecution failed(WorkflowDefinition definition, List<StepOutcome> steps,
                                    String detail, WorkflowBudget budget, Instant finishedAt) {
        return new WorkflowExecution(definition.workflowId(), definition.version(), Status.FAILED,
                null, List.copyOf(steps), budget.stepsTaken(), budget.tokensUsed(),
                budget.costUsedMicros(), detail, budget.startedAt(), finishedAt);
    }

    static WorkflowExecution refused(String workflowId, String message, Instant startedAt) {
        return new WorkflowExecution(workflowId, null, Status.REFUSED, null, List.of(), 0, 0, 0,
                message, startedAt, startedAt);
    }

    /** True when the run completed or was stopped by a bound — i.e. nothing is broken. */
    public boolean isHealthy() {
        return status == Status.COMPLETED || status == Status.ABORTED;
    }

    private static String describe(WorkflowBudget.AbortReason reason) {
        return switch (reason) {
            case STEP_LIMIT -> "Stopped: the workflow reached its step limit.";
            case DEADLINE -> "Stopped: the workflow reached its time limit.";
            case TOKEN_BUDGET -> "Stopped: the workflow reached its token budget.";
            case COST_BUDGET -> "Stopped: the workflow reached its cost budget.";
            case TOOL_NOT_ALLOWED -> "Stopped: a step attempted a tool this workflow may not use.";
        };
    }
}
