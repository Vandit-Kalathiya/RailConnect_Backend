package com.railconnect.booking_service.repository;

import com.railconnect.booking_service.entity.Booking;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, String> {
    Optional<Booking> findByPnr(String pnr);
    Page<Booking> findByUserId(String userId, Pageable pageable);
    Optional<Booking> findByHoldReference(String holdReference);

    @Query("SELECT b FROM Booking b WHERE b.status = 'CONFIRMED' AND (b.travelDate = :today OR b.travelDate = :tomorrow) AND (b.departureAlertSent IS NULL OR b.departureAlertSent = false)")
    List<Booking> findUpcomingConfirmedBookingsForAlert(@Param("today") LocalDate today, @Param("tomorrow") LocalDate tomorrow);

    @Modifying
    @Query("DELETE FROM Booking b WHERE b.userId = :userId")
    int deleteAllByUserId(@Param("userId") String userId);
}

