package com.railconnect.insight_service.accessibility;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StationAccessibilityAttributeRepository
        extends JpaRepository<StationAccessibilityAttributeEntity, String> {

    List<StationAccessibilityAttributeEntity> findByStationCode(String stationCode);

    java.util.Optional<StationAccessibilityAttributeEntity> findByStationCodeAndAttribute(
            String stationCode, StationAccessibilityAttribute attribute);
}
