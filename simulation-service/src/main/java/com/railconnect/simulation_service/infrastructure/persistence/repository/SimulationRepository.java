package com.railconnect.simulation_service.infrastructure.persistence.repository;

import com.railconnect.simulation_service.domain.simulation.Simulation;
import com.railconnect.simulation_service.domain.simulation.SimulationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SimulationRepository extends JpaRepository<Simulation, UUID> {
    Optional<Simulation> findByName(String name);
    List<Simulation> findByStatus(SimulationStatus status);
}
