package com.railconnect.insight_service.accessibility;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AccessibilityProfileRepository extends JpaRepository<AccessibilityProfileEntity, String> {
}
