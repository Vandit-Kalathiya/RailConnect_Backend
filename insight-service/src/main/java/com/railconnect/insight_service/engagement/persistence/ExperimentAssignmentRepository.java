package com.railconnect.insight_service.engagement.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ExperimentAssignmentRepository extends JpaRepository<ExperimentAssignmentEntity, ExperimentAssignmentEntity.Key> {

    Optional<ExperimentAssignmentEntity> findById(ExperimentAssignmentEntity.Key key);
}
