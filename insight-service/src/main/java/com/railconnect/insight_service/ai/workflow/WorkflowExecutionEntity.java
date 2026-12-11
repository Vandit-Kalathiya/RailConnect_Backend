package com.railconnect.insight_service.ai.workflow;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * A persisted workflow execution (T22 / Notion Feature 05).
 * <p>
 * The runtime enforced bounds but nothing recorded them, so a runaway execution left no trace: an
 * operator could see that the service was spending, but not which workflow, under what limits, or
 * where it stopped. This row is what makes an abort diagnosable after the fact.
 * <p>
 * The bounds are stored alongside the run rather than read from current configuration. Configuration
 * changes; an audit needs the limits that were actually in force when the run happened.
 */
@Entity
@Table(name = "workflow_execution")
@Getter
@Setter
@NoArgsConstructor
public class WorkflowExecutionEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id = UUID.randomUUID().toString();

    @Column(name = "workflow_id", length = 80, nullable = false)
    private String workflowId;

    @Column(name = "definition_version", length = 40, nullable = false)
    private String definitionVersion;

    @Column(name = "user_id", length = 36)
    private String userId;

    @Column(name = "correlation_id", length = 80)
    private String correlationId;

    @Column(name = "status", length = 20, nullable = false)
    private String status;

    /** Which bound stopped the run, when it was aborted. */
    @Column(name = "abort_reason", length = 40)
    private String abortReason;

    @Column(name = "steps_taken", nullable = false)
    private int stepsTaken;

    @Column(name = "tokens_used", nullable = false)
    private long tokensUsed;

    @Column(name = "cost_used_micros", nullable = false)
    private long costUsedMicros;

    @Column(name = "max_steps", nullable = false)
    private int maxSteps;

    @Column(name = "deadline_ms", nullable = false)
    private long deadlineMs;

    @Column(name = "token_budget", nullable = false)
    private long tokenBudget;

    @Column(name = "cost_budget_micros", nullable = false)
    private long costBudgetMicros;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "finished_at")
    private Instant finishedAt;
}
