package com.railconnect.insight_service.station;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StationFacilityRepository extends JpaRepository<StationFacilityEntity, String> {

    List<StationFacilityEntity> findByStationCode(String stationCode);

    Optional<StationFacilityEntity> findByStationCodeAndCategory(String stationCode, FacilityCategory category);
}
