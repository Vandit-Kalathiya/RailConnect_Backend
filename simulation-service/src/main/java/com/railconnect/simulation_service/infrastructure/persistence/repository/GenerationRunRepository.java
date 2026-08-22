package com.railconnect.simulation_service.infrastructure.persistence.repository;

import com.railconnect.simulation_service.scheduling.run.GenerationRun;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface GenerationRunRepository extends JpaRepository<GenerationRun, UUID> {
    List<GenerationRun> findBySimulationIdOrderByStartTimeDesc(UUID simulationId);
}
