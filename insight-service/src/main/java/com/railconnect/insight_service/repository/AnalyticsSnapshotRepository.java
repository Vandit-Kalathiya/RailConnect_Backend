package com.railconnect.insight_service.repository;

import com.railconnect.insight_service.entity.AnalyticsSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public interface AnalyticsSnapshotRepository extends JpaRepository<AnalyticsSnapshot, String> {
    Optional<AnalyticsSnapshot> findBySnapshotDate(LocalDate snapshotDate);
    Optional<AnalyticsSnapshot> findTopByOrderBySnapshotDateDesc();
}
