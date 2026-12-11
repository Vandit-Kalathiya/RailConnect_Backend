package com.railconnect.insight_service.ai.workflow;

import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.context.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Persists workflow executions and their steps (T22 / Notion Feature 05).
 * <p>
 * Recording runs in its own transaction ({@code REQUIRES_NEW}). That is deliberate: a workflow that
 * fails or aborts must still leave a record of having done so. If the audit row were written in the
 * caller's transaction, a rollback would erase exactly the evidence an operator needs — the run that
 * went wrong.
 * <p>
 * Recording is also best-effort. A failure to persist an audit row must not change the outcome of
 * the workflow itself, because the workflow's result is what the caller acts on.
 */
@Service
public class WorkflowExecutionRecorder {

    private static final Logger log = LoggerFactory.getLogger(WorkflowExecutionRecorder.class);

    private final WorkflowExecutionRepository executionRepository;
    private final WorkflowStepRepository stepRepository;
    private final Clock clock;

    public WorkflowExecutionRecorder(WorkflowExecutionRepository executionRepository,
                                     WorkflowStepRepository stepRepository,
                                     Clock clock) {
        this.executionRepository = executionRepository;
        this.stepRepository = stepRepository;
        this.clock = clock;
    }

    /**
     * Records a completed execution and its steps.
     *
     * @return the persisted execution id, or null when recording failed
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String record(WorkflowDefinition definition, WorkflowExecution execution) {
        try {
            WorkflowExecutionEntity entity = new WorkflowExecutionEntity();
            entity.setWorkflowId(definition.workflowId());
            entity.setDefinitionVersion(definition.version());
            entity.setStatus(execution.status().name());
            entity.setAbortReason(execution.abortReason() != null ? execution.abortReason().name() : null);
            entity.setStepsTaken(execution.stepsTaken());
            entity.setTokensUsed(execution.tokensUsed());
            entity.setCostUsedMicros(execution.costUsedMicros());

            // The bounds as they were for this run, not as they are now. Configuration changes, and
            // an audit needs the limits that were actually in force.
            entity.setMaxSteps(definition.maxSteps());
            entity.setDeadlineMs(definition.deadlineMs());
            entity.setTokenBudget(definition.tokenBudget());
            entity.setCostBudgetMicros(definition.costBudgetMicros());

            entity.setUserId(safeUserId());
            entity.setCorrelationId(CorrelationContext.getCorrelationId());
            entity.setStartedAt(execution.startedAt() != null ? execution.startedAt() : clock.instant());
            entity.setFinishedAt(execution.finishedAt());

            WorkflowExecutionEntity saved = executionRepository.save(entity);

            // Step rows are written after the execution, since they reference it.
            List<WorkflowExecution.StepOutcome> steps = execution.steps();
            for (int i = 0; i < steps.size(); i++) {
                WorkflowExecution.StepOutcome outcome = steps.get(i);
                WorkflowStepEntity step = new WorkflowStepEntity();
                step.setExecutionId(saved.getId());
                step.setStepIndex(outcome.index());
                step.setName(outcome.name() != null ? truncate(outcome.name(), 120) : "step-" + i);
                step.setOutcome(normalizeOutcome(outcome.outcome()));
                step.setStepType(resolveStepType(definition, outcome.index()));
                step.setSideEffecting(resolveSideEffecting(definition, outcome.index()));
                step.setDetail(truncate(outcome.detail(), 500));
                step.setStartedAt(saved.getStartedAt());
                stepRepository.save(step);
            }

            if (execution.status() == WorkflowExecution.Status.ABORTED) {
                log.warn("Workflow '{}' aborted: {} ({} step(s), {} tokens, {} micro-cost)",
                        definition.workflowId(), execution.abortReason(), execution.stepsTaken(),
                        execution.tokensUsed(), execution.costUsedMicros());
            }
            return saved.getId();

        } catch (Exception ex) {
            // Best-effort: the workflow's result is what the caller acts on, so a failure to record
            // must not turn a successful run into an error.
            log.error("Failed to record workflow execution for '{}': {}",
                    definition.workflowId(), ex.getMessage());
            return null;
        }
    }

    /** Recent executions of a workflow, for an operator investigating a run. */
    @Transactional(readOnly = true)
    public List<WorkflowExecutionEntity> recentExecutions(String workflowId) {
        return executionRepository.findByWorkflowIdOrderByStartedAtDesc(workflowId);
    }

    /** Recent aborted executions: the runs a bound stopped, which is what an operator looks for. */
    @Transactional(readOnly = true)
    public List<WorkflowExecutionEntity> recentAborts() {
        return executionRepository.findByAbortReasonIsNotNullOrderByStartedAtDesc();
    }

    /** The steps of one execution, in order. */
    @Transactional(readOnly = true)
    public List<WorkflowStepEntity> stepsOf(String executionId) {
        return stepRepository.findByExecutionIdOrderByStepIndexAsc(executionId);
    }

    /** The caller's id, or null when the run was not user-initiated (e.g. a scheduled job). */
    private static String safeUserId() {
        try {
            return UserContext.isAuthenticated() ? UserContext.getUserId() : null;
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * The step's declared type.
     * <p>
     * Falls back to MODEL when the index is out of range, which should not happen; recording an
     * approximate type is better than losing the step row entirely.
     */
    private static String resolveStepType(WorkflowDefinition definition, int index) {
        if (index >= 0 && index < definition.steps().size()) {
            return definition.steps().get(index).type().name();
        }
        return WorkflowDefinition.StepType.MODEL.name();
    }

    private static boolean resolveSideEffecting(WorkflowDefinition definition, int index) {
        return index >= 0 && index < definition.steps().size()
                && definition.steps().get(index).sideEffecting();
    }

    /** Maps an outcome to the values the CHECK constraint allows. */
    private static String normalizeOutcome(String outcome) {
        if (outcome == null) {
            return "SKIPPED";
        }
        return switch (outcome.toUpperCase()) {
            case "SUCCEEDED", "FAILED", "REJECTED", "SKIPPED", "PENDING" -> outcome.toUpperCase();
            default -> "SKIPPED";
        };
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
