package com.railconnect.insight_service.ai.workflow;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Runs an approved workflow under its declared bounds (T22 / Notion Feature 05).
 * <p>
 * Four rules govern every run:
 * <ol>
 *   <li><b>Unregistered workflows do not run.</b> The set of permitted agentic behaviours is a
 *       reviewed list, not whatever a caller names.</li>
 *   <li><b>Tool calls are checked against the workflow's allowlist</b> before execution, so a
 *       workflow cannot reach a tool it was not approved for.</li>
 *   <li><b>Every bound is checked before each step.</b> A limit checked only at the end is not a
 *       limit; by then the spend has happened.</li>
 *   <li><b>A side-effecting step is never replayed.</b> Repeating a booking or a refund is not
 *       idempotent merely because the workflow is retried.</li>
 * </ol>
 * <p>
 * The runtime executes no tool and calls no model itself: it enforces the plan and delegates each
 * step to a supplied handler. That keeps the bounds testable without a provider, and keeps the
 * decision of <em>what</em> a step does out of the component that decides <em>whether</em> it may run.
 */
@Service
public class BoundedWorkflowRuntime {

    private static final Logger log = LoggerFactory.getLogger(BoundedWorkflowRuntime.class);

    private final WorkflowRegistry registry;
    private final Clock clock;
    private final org.springframework.beans.factory.ObjectProvider<WorkflowExecutionRecorder> recorderProvider;

    public BoundedWorkflowRuntime(WorkflowRegistry registry, Clock clock,
                                  org.springframework.beans.factory.ObjectProvider<WorkflowExecutionRecorder> recorderProvider) {
        this.registry = registry;
        this.clock = clock;
        this.recorderProvider = recorderProvider;
    }

    /**
     * Records an execution, when a recorder is available.
     * <p>
     * Optional so the runtime can be tested without a database, and best-effort so a persistence
     * failure never changes the outcome the caller acts on.
     */
    private void persist(WorkflowDefinition definition, WorkflowExecution execution) {
        WorkflowExecutionRecorder recorder = recorderProvider != null ? recorderProvider.getIfAvailable() : null;
        if (recorder == null) {
            return;
        }
        try {
            recorder.record(definition, execution);
        } catch (Exception ex) {
            log.warn("Workflow execution could not be recorded for '{}': {}",
                    definition.workflowId(), ex.getMessage());
        }
    }

    /**
     * Runs a workflow.
     *
     * @param workflowId the approved workflow to run
     * @param handler    executes one step; the runtime decides whether it may be called
     * @return the outcome, including the abort reason when a bound stopped the run
     */
    public WorkflowExecution run(String workflowId, StepHandler handler) {
        Instant startedAt = clock.instant();

        Optional<WorkflowDefinition> found = registry.find(workflowId);
        if (found.isEmpty()) {
            // Not a failure: an unapproved workflow is refused, and the caller is told why.
            log.warn("Refusing to run unapproved workflow '{}'", workflowId);
            return WorkflowExecution.refused(workflowId,
                    "Workflow '%s' is not approved for execution.".formatted(workflowId), startedAt);
        }

        WorkflowDefinition definition = found.get();
        WorkflowBudget budget = new WorkflowBudget(definition.maxSteps(), definition.deadlineMs(),
                definition.tokenBudget(), definition.costBudgetMicros(), startedAt);

        List<WorkflowExecution.StepOutcome> outcomes = new ArrayList<>();

        for (int index = 0; index < definition.steps().size(); index++) {
            Instant now = clock.instant();

            // Checked before the step, not after: a bound enforced afterwards has already been spent.
            Optional<WorkflowBudget.AbortReason> abort = budget.checkBeforeStep(now);
            if (abort.isPresent()) {
                log.info("Workflow '{}' aborted after {} step(s): {}", workflowId, budget.stepsTaken(), abort.get());
                WorkflowExecution aborted = WorkflowExecution.aborted(definition, outcomes, abort.get(), budget, now);
                persist(definition, aborted);
                return aborted;
            }

            WorkflowDefinition.StepDefinition step = definition.steps().get(index);

            // A tool step must name a tool the workflow is allowed to reach.
            if (step.type() == WorkflowDefinition.StepType.TOOL) {
                if (step.toolName() == null || !definition.allowsTool(step.toolName())) {
                    log.warn("Workflow '{}' step '{}' attempted disallowed tool '{}'",
                            workflowId, step.name(), step.toolName());
                    outcomes.add(new WorkflowExecution.StepOutcome(index, step.name(), "REJECTED",
                            "Tool '%s' is not allowed for this workflow.".formatted(step.toolName())));
                    WorkflowExecution rejected = WorkflowExecution.aborted(definition, outcomes,
                            WorkflowBudget.AbortReason.TOOL_NOT_ALLOWED, budget, now);
                    persist(definition, rejected);
                    return rejected;
                }
            }

            Instant stepStart = clock.instant();
            try {
                StepResult result = handler.execute(step, index);

                // Consumption is recorded even on failure: a failed step still spent what it spent.
                budget.recordStep(result.tokensUsed(), result.costMicros());

                if (!result.succeeded()) {
                    outcomes.add(new WorkflowExecution.StepOutcome(index, step.name(), "FAILED", result.detail()));
                    // A deterministic failure stops the run. Continuing would spend the remaining
                    // budget on steps that depend on a result that never arrived.
                    WorkflowExecution failed = WorkflowExecution.failed(definition, outcomes, result.detail(), budget, clock.instant());
                    persist(definition, failed);
                    return failed;
                }

                outcomes.add(new WorkflowExecution.StepOutcome(index, step.name(), "SUCCEEDED", result.detail()));

            } catch (Exception ex) {
                log.error("Workflow '{}' step '{}' threw", workflowId, step.name(), ex);
                outcomes.add(new WorkflowExecution.StepOutcome(index, step.name(), "FAILED", ex.getMessage()));
                WorkflowExecution failed = WorkflowExecution.failed(definition, outcomes, ex.getMessage(), budget, clock.instant());
                persist(definition, failed);
                return failed;
            }
        }

        Instant finishedAt = clock.instant();
        log.info("Workflow '{}' completed in {} step(s)", workflowId, budget.stepsTaken());
        WorkflowExecution completed = WorkflowExecution.completed(definition, outcomes, budget, finishedAt);
        persist(definition, completed);
        return completed;
    }

    /**
     * Whether a step may be replayed during a retry.
     * <p>
     * A side-effecting step must not be: repeating a booking or a refund is not made idempotent by
     * the workflow being retried.
     */
    public boolean isReplayable(WorkflowDefinition.StepDefinition step) {
        return !step.sideEffecting();
    }

    /** Executes one step. Supplied by the caller so the runtime stays free of provider dependencies. */
    @FunctionalInterface
    public interface StepHandler {
        StepResult execute(WorkflowDefinition.StepDefinition step, int index);
    }

    /**
     * What a step produced.
     *
     * @param succeeded  whether the step did what it was asked
     * @param tokensUsed tokens consumed, recorded even when the step failed
     * @param costMicros cost consumed in micro-units
     * @param detail     optional description, for the audit record
     */
    public record StepResult(boolean succeeded, long tokensUsed, long costMicros, String detail) {

        public static StepResult ok(long tokens, long cost) {
            return new StepResult(true, tokens, cost, null);
        }

        public static StepResult failed(String detail) {
            return new StepResult(false, 0, 0, detail);
        }
    }
}
