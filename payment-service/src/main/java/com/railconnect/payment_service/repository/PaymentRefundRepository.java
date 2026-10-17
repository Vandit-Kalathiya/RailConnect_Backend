package com.railconnect.payment_service.repository;

import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.entity.PaymentRefund;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRefundRepository extends JpaRepository<PaymentRefund, String> {

    @Query("SELECT r FROM PaymentRefund r WHERE r.transaction.id = :transactionId")
    List<PaymentRefund> findByTransactionId(@Param("transactionId") String transactionId);

    Optional<PaymentRefund> findByIdempotencyKey(String idempotencyKey);

    Optional<PaymentRefund> findByProviderRefundId(String providerRefundId);

    /** Used by reconciliation — find stuck REFUND_PROCESSING older than threshold */
    @Query("SELECT r FROM PaymentRefund r WHERE r.status = :status AND r.requestedAt < :before")
    List<PaymentRefund> findByStatusAndRequestedAtBefore(
        @Param("status") RefundStatus status,
        @Param("before") Instant before,
        Pageable pageable);

    /** Fetch all non-terminal refunds for a transaction — used in partial refund accounting */
    @Query("SELECT r FROM PaymentRefund r WHERE r.transaction.id = :transactionId AND r.status = :status")
    List<PaymentRefund> findByTransactionIdAndStatus(
        @Param("transactionId") String transactionId,
        @Param("status") RefundStatus status);
}
