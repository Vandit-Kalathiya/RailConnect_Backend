package com.railconnect.train_catalog_service.repository;

import com.railconnect.train_catalog_service.entity.Train;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TrainRepository extends JpaRepository<Train, String> {
    Optional<Train> findByTrainNumber(String trainNumber);

    @Query("SELECT DISTINCT t FROM Train t " +
           "LEFT JOIN t.schedules s1 " +
           "LEFT JOIN t.schedules s2 " +
           "WHERE t.active = true AND (" +
           "  (s1 IS NOT NULL AND s2 IS NOT NULL AND UPPER(TRIM(s1.stationCode)) = UPPER(TRIM(:origin)) AND UPPER(TRIM(s2.stationCode)) = UPPER(TRIM(:destination)) AND s1.stopNumber < s2.stopNumber) " +
           "  OR (UPPER(TRIM(t.sourceStationCode)) = UPPER(TRIM(:origin)) AND UPPER(TRIM(t.destinationStationCode)) = UPPER(TRIM(:destination)))" +
           ")")
    List<Train> findTrainsBetweenStations(@Param("origin") String origin, @Param("destination") String destination);
}
