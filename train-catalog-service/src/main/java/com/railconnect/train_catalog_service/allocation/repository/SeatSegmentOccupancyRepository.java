package com.railconnect.train_catalog_service.allocation.repository;

import com.railconnect.train_catalog_service.allocation.entity.SeatSegmentOccupancyEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface SeatSegmentOccupancyRepository extends JpaRepository<SeatSegmentOccupancyEntity, String> {

    List<SeatSegmentOccupancyEntity> findByTrainOperationId(String trainOperationId);

    List<SeatSegmentOccupancyEntity> findByTrainOperationIdAndTravelClass(String trainOperationId, String travelClass);

    List<SeatSegmentOccupancyEntity> findByTrainIdAndTravelDate(String trainId, LocalDate travelDate);

    Optional<SeatSegmentOccupancyEntity> findByTrainOperationIdAndCoachNumberAndSeatNumber(
        String trainOperationId, String coachNumber, int seatNumber
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SeatSegmentOccupancyEntity s WHERE s.id = :id")
    Optional<SeatSegmentOccupancyEntity> findByIdForUpdate(@Param("id") String id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SeatSegmentOccupancyEntity s WHERE s.id IN :ids")
    List<SeatSegmentOccupancyEntity> findAllByIdForUpdate(@Param("ids") List<String> ids);
}
