package com.railconnect.simulation_service.infrastructure.persistence.repository;

import com.railconnect.simulation_service.domain.train.TrainLifecycleState;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TrainOperationRepository extends JpaRepository<TrainOperation, UUID> {

    boolean existsByTrainIdAndJourneyDateAndSimulationId(String trainId, LocalDate journeyDate, UUID simulationId);

    Optional<TrainOperation> findByTrainIdAndJourneyDateAndSimulationId(String trainId, LocalDate journeyDate, UUID simulationId);

    boolean existsByTrainIdAndJourneyDate(String trainId, LocalDate journeyDate);

    Optional<TrainOperation> findBySimulationIdAndTrainNumberAndJourneyDate(UUID simulationId, String trainNumber, LocalDate journeyDate);

    Optional<TrainOperation> findFirstByTrainIdAndSimulationId(String trainId, UUID simulationId);

    List<TrainOperation> findBySimulationId(UUID simulationId);

    List<TrainOperation> findBySimulationIdAndState(UUID simulationId, TrainLifecycleState state);

    List<TrainOperation> findBySimulationIdAndStateIn(UUID simulationId, Collection<TrainLifecycleState> states);

    @Query("SELECT o FROM TrainOperation o WHERE o.simulationId = :simulationId AND o.state NOT IN ('COMPLETED', 'CANCELLED', 'TERMINATED')")
    List<TrainOperation> findActiveOperationsBySimulationId(@Param("simulationId") UUID simulationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM TrainOperation o WHERE o.id = :id")
    Optional<TrainOperation> findByIdForUpdate(@Param("id") UUID id);
}
