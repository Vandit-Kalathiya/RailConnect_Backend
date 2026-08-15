package com.railconnect.train_catalog_service.repository;

import com.railconnect.train_catalog_service.entity.Schedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ScheduleRepository extends JpaRepository<Schedule, String> {
    List<Schedule> findByTrainIdOrderByStopNumberAsc(String trainId);
}
