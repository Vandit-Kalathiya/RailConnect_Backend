package com.railconnect.simulation_service.infrastructure.persistence.repository;

import com.railconnect.simulation_service.simulation.delay.DelayEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DelayEventRepository extends JpaRepository<DelayEvent, UUID> {
    List<DelayEvent> findBySimulationId(UUID simulationId);
    List<DelayEvent> findBySimulationIdOrderByStartTimeDesc(UUID simulationId);
    List<DelayEvent> findByTrainOperationIdOrderByStartTimeAsc(UUID trainOperationId);
    List<DelayEvent> findByParentDelayId(UUID parentDelayId);
    void deleteByTrainOperationId(UUID trainOperationId);
}
