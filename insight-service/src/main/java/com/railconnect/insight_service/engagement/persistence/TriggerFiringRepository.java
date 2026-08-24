package com.railconnect.insight_service.engagement.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TriggerFiringRepository extends JpaRepository<TriggerFiringEntity, String> {
}
