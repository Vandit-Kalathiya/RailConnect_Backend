package com.railconnect.booking_service.repository;

import com.railconnect.booking_service.entity.Booking;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, String> {
    Optional<Booking> findByPnr(String pnr);
    Page<Booking> findByUserId(String userId, Pageable pageable);
    Optional<Booking> findByHoldReference(String holdReference);
}
