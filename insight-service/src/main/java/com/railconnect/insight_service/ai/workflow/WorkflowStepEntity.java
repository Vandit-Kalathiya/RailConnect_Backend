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
 * One persisted step of a workflow execution (T22 / Notion Feature 05).
 * <p>
 * A run recorded only as "aborted" says nothing about where or why. The per-step rows are what make
 * a runaway execution diagnosable: which step consumed the budget, which tool was rejected, and how
 * far the run got before it stopped.
 */
@Entity
@Table(name = "workflow_step")
@Getter
@Setter
@NoArgsConstructor
public class WorkflowStepEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id = UUID.randomUUID().toString();

    @Column(name = "execution_id", length = 36, nullable = false)
    private String executionId;

    @Column(name = "step_index", nullable = false)
    private int stepIndex;

    @Column(name = "step_type", length = 20, nullable = false)
    private String stepType;

    @Column(name = "name", length = 120, nullable = false)
    private String name;

    @Column(name = "outcome", length = 20, nullable = false)
    private String outcome;

    /**
     * Whether this step can change state outside the workflow.
     * <p>
     * Recorded so a replay can skip it: repeating a booking or a refund is not made idempotent by
     * the workflow being retried.
     */
    @Column(name = "side_effecting", nullable = false)
    private boolean sideEffecting;

    @Column(name = "detail", length = 500)
    private String detail;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "duration_ms")
    private Long durationMs;
}
