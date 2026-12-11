package com.railconnect.insight_service.ai.workflow;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WorkflowExecutionRepository extends JpaRepository<WorkflowExecutionEntity, String> {

    List<WorkflowExecutionEntity> findByWorkflowIdOrderByStartedAtDesc(String workflowId);

    List<WorkflowExecutionEntity> findByAbortReasonIsNotNullOrderByStartedAtDesc();

    List<WorkflowExecutionEntity> findByUserIdOrderByStartedAtDesc(String userId);
}
