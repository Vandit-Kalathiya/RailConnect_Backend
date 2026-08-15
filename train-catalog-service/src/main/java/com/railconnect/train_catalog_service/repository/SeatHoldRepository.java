package com.railconnect.train_catalog_service.repository;

import com.railconnect.train_catalog_service.entity.SeatHold;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface SeatHoldRepository extends JpaRepository<SeatHold, String> {
    Optional<SeatHold> findByHoldReference(String holdReference);
    List<SeatHold> findByStatusAndExpiresAtBefore(String status, Instant now);
}
