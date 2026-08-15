package com.railconnect.booking_service.repository;

import com.railconnect.booking_service.entity.BookingAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BookingAuditLogRepository extends JpaRepository<BookingAuditLog, String> {
    List<BookingAuditLog> findByBookingIdOrderByCreatedAtDesc(String bookingId);
}
