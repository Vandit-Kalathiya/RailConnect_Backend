package com.railconnect.simulation_service.infrastructure.persistence.repository;

import com.railconnect.simulation_service.dispatch.DispatchDecision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DispatchDecisionRepository extends JpaRepository<DispatchDecision, UUID> {
    List<DispatchDecision> findBySimulationIdOrderByCreatedAtDesc(UUID simulationId);
    List<DispatchDecision> findByTrainOperationIdOrderByCreatedAtDesc(UUID trainOperationId);
}
