package com.railconnect.payment_service.repository;

import com.railconnect.payment_service.entity.PaymentWebhook;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentWebhookRepository extends JpaRepository<PaymentWebhook, String> {
    boolean existsByEventId(String eventId);
}
