package com.railconnect.payment_service.repository;

import com.railconnect.payment_service.entity.PaymentOutbox;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PaymentOutboxRepository extends JpaRepository<PaymentOutbox, String> {

    /** Fetch unpublished events in FIFO order for the outbox publisher */
    @Query("SELECT o FROM PaymentOutbox o WHERE o.publishedAt IS NULL ORDER BY o.createdAt ASC")
    List<PaymentOutbox> findUnpublished(Pageable pageable);

    /** Fetch events that have been attempted but failed (retry candidates) */
    @Query("SELECT o FROM PaymentOutbox o WHERE o.publishedAt IS NULL AND o.attemptCount > 0 ORDER BY o.createdAt ASC")
    List<PaymentOutbox> findFailedAttempts(Pageable pageable);
}
