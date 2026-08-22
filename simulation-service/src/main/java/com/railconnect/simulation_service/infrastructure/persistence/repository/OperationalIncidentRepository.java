package com.railconnect.simulation_service.infrastructure.persistence.repository;

import com.railconnect.simulation_service.ai.model.OperationalIncident;
import com.railconnect.simulation_service.simulation.delay.DelayCause;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface OperationalIncidentRepository extends JpaRepository<OperationalIncident, UUID> {
    List<OperationalIncident> findByCause(DelayCause cause);
    List<OperationalIncident> findBySimulationId(UUID simulationId);
}
