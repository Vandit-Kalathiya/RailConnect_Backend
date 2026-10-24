package com.railconnect.simulation_service.infrastructure.persistence.repository;

import com.railconnect.simulation_service.domain.train.ScheduleStop;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ScheduleStopRepository extends JpaRepository<ScheduleStop, UUID> {
    List<ScheduleStop> findByTrainOperationIdOrderByStopSequenceAsc(UUID trainOperationId);
    List<ScheduleStop> findByStationId(UUID stationId);
    List<ScheduleStop> findByStationCode(String stationCode);
    void deleteByTrainOperationId(UUID trainOperationId);
}
