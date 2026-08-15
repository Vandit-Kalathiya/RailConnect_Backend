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
           "JOIN t.schedules s1 " +
           "JOIN t.schedules s2 " +
           "WHERE s1.stationCode = :origin " +
           "AND s2.stationCode = :destination " +
           "AND s1.stopNumber < s2.stopNumber " +
           "AND t.active = true")
    List<Train> findTrainsBetweenStations(@Param("origin") String origin, @Param("destination") String destination);
}
