package com.railconnect.booking_service.repository;

import com.railconnect.booking_service.entity.BookingPassenger;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BookingPassengerRepository extends JpaRepository<BookingPassenger, String> {
    List<BookingPassenger> findByBookingId(String bookingId);
}
