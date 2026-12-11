package com.railconnect.insight_service.ai.workflow;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WorkflowStepRepository extends JpaRepository<WorkflowStepEntity, String> {

    List<WorkflowStepEntity> findByExecutionIdOrderByStepIndexAsc(String executionId);
}
