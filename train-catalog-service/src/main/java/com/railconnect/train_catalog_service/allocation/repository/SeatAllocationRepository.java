package com.railconnect.train_catalog_service.allocation.repository;

import com.railconnect.train_catalog_service.allocation.entity.SeatAllocationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface SeatAllocationRepository extends JpaRepository<SeatAllocationEntity, String> {

    Optional<SeatAllocationEntity> findByIdempotencyKey(String idempotencyKey);

    Optional<SeatAllocationEntity> findByHoldReference(String holdReference);

    List<SeatAllocationEntity> findByTrainOperationId(String trainOperationId);

    @Query("SELECT a FROM SeatAllocationEntity a WHERE a.status = 'HELD' AND a.expiresAt < :now")
    List<SeatAllocationEntity> findExpiredHolds(@Param("now") Instant now);
}
