package com.railconnect.insight_service.disruption;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ImpactAssessmentRepository extends JpaRepository<ImpactAssessmentEntity, String> {

    List<ImpactAssessmentEntity> findByCaseId(String caseId);

    List<ImpactAssessmentEntity> findByCaseIdAndImpact(String caseId, ImpactLevel impact);

    List<ImpactAssessmentEntity> findByJourneyId(String journeyId);
}
