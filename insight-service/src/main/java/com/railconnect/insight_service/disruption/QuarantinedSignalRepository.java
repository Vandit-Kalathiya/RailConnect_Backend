package com.railconnect.insight_service.disruption;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface QuarantinedSignalRepository extends JpaRepository<QuarantinedSignalEntity, String> {
}
