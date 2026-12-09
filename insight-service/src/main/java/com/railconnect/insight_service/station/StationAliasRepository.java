package com.railconnect.insight_service.station;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StationAliasRepository extends JpaRepository<StationAliasEntity, String> {

    Optional<StationAliasEntity> findByAliasNormalized(String aliasNormalized);

    List<StationAliasEntity> findByStationCode(String stationCode);
}
