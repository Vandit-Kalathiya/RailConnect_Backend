package com.railconnect.insight_service.ai.workflow;

import java.util.List;
import java.util.Set;

/**
 * An approved multi-step workflow (T22 / Notion Feature 05).
 * <p>
 * Every bound is declared here rather than configured at the call site, so a workflow cannot be run
 * with looser limits than it was approved for. A definition is a contract: what the workflow may do,
 * which tools it may reach, and what it may spend.
 *
 * @param workflowId          stable identifier
 * @param version             version of this definition, recorded on every execution
 * @param description         what the workflow does, for the registry listing
 * @param steps               the ordered steps
 * @param allowedTools        the only tools any step may call
 * @param maxSteps            hard step limit
 * @param deadlineMs          wall-clock limit for the whole run
 * @param tokenBudget         maximum tokens across the run
 * @param costBudgetMicros    maximum cost in micro-units, so the budget needs no floating point
 * @param confirmationRequired whether a human must confirm before any side-effecting step
 */
public record WorkflowDefinition(
        String workflowId,
        String version,
        String description,
        List<StepDefinition> steps,
        Set<String> allowedTools,
        int maxSteps,
        long deadlineMs,
        long tokenBudget,
        long costBudgetMicros,
        boolean confirmationRequired) {

    public WorkflowDefinition {
        if (workflowId == null || workflowId.isBlank()) {
            throw new IllegalArgumentException("A workflow requires an id");
        }
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("A workflow requires a version");
        }
        if (maxSteps <= 0) {
            throw new IllegalArgumentException("maxSteps must be positive");
        }
        if (deadlineMs <= 0) {
            throw new IllegalArgumentException("deadlineMs must be positive");
        }
        // A workflow with no tool allowlist could reach any tool. An empty set means "no tools",
        // which is a valid workflow, but null is a definition error.
        allowedTools = allowedTools != null ? Set.copyOf(allowedTools) : Set.of();
        steps = steps != null ? List.copyOf(steps) : List.of();

        // The declared steps cannot exceed the step limit, or the workflow could never complete and
        // would abort partway through every run.
        if (steps.size() > maxSteps) {
            throw new IllegalArgumentException(
                    "Workflow '%s' declares %d steps but maxSteps is %d; it could never complete"
                            .formatted(workflowId, steps.size(), maxSteps));
        }
    }

    /** Whether a tool may be called by this workflow. */
    public boolean allowsTool(String toolName) {
        return toolName != null && allowedTools.contains(toolName);
    }

    /** One step in a workflow. */
    public record StepDefinition(StepType type, String name, String toolName, boolean sideEffecting) {

        public StepDefinition {
            if (type == null) {
                throw new IllegalArgumentException("A step requires a type");
            }
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("A step requires a name");
            }
        }

        /** A model step. */
        public static StepDefinition model(String name) {
            return new StepDefinition(StepType.MODEL, name, null, false);
        }

        /** A tool step. */
        public static StepDefinition tool(String name, String toolName) {
            return new StepDefinition(StepType.TOOL, name, toolName, false);
        }

        /**
         * A tool step that changes state outside the workflow.
         * <p>
         * Flagged explicitly because a side-effecting step must not be replayed: repeating a booking
         * or a refund is not idempotent merely because the workflow is retried.
         */
        public static StepDefinition sideEffectingTool(String name, String toolName) {
            return new StepDefinition(StepType.TOOL, name, toolName, true);
        }
    }

    /** What a step does. */
    public enum StepType {
        MODEL,
        TOOL,
        VALIDATION,
        FALLBACK
    }
}
