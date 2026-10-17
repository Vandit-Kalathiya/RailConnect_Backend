package com.railconnect.payment_service.repository;

import com.railconnect.payment_service.entity.ProviderLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProviderLogRepository extends JpaRepository<ProviderLog, String> {

    List<ProviderLog> findByTransactionIdOrderByOccurredAtAsc(String transactionId);

    List<ProviderLog> findByRefundIdOrderByOccurredAtAsc(String refundId);
}
