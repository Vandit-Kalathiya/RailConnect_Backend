package com.railconnect.booking_service.repository;

import com.railconnect.booking_service.entity.Cancellation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CancellationRepository extends JpaRepository<Cancellation, String> {
    Optional<Cancellation> findByPnr(String pnr);
}
