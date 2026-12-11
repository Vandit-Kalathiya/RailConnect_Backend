package com.railconnect.payment_service.repository;

import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.entity.PaymentTransaction;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, String> {

    Optional<PaymentTransaction> findByIdempotencyKey(String idempotencyKey);

    Optional<PaymentTransaction> findByProviderTransactionId(String providerTransactionId);

    List<PaymentTransaction> findByBookingId(String bookingId);

    List<PaymentTransaction> findByPnr(String pnr);

    /** Used by expiry job — find stale PENDING transactions */
    @Query("SELECT t FROM PaymentTransaction t WHERE t.status = :status AND t.createdAt < :before ORDER BY t.createdAt ASC")
    List<PaymentTransaction> findByStatusAndCreatedAtBefore(
        @Param("status") PaymentStatus status,
        @Param("before") Instant before,
        Pageable pageable);

    /** Used by reconciliation job — find non-terminal transactions older than threshold */
    @Query("SELECT t FROM PaymentTransaction t WHERE t.status NOT IN :terminalStatuses AND t.createdAt < :before ORDER BY t.createdAt ASC")
    List<PaymentTransaction> findNonTerminalOlderThan(
        @Param("terminalStatuses") List<PaymentStatus> terminalStatuses,
        @Param("before") Instant before,
        Pageable pageable);

    /** Pessimistic lock for refund initiation critical section (use alongside Redis lock) */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM PaymentTransaction t WHERE t.id = :id")
    Optional<PaymentTransaction> findByIdWithLock(@Param("id") String id);

    @Modifying
    @Query("UPDATE PaymentTransaction t SET t.userId = null, t.updatedAt = CURRENT_TIMESTAMP WHERE t.userId = :userId")
    int anonymizeUserById(@Param("userId") String userId);
}
