package com.railconnect.payment_service.event;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.event.EventEnvelope;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Consumes {@code UserDeleted} events from {@code user.events} to unlink
 * the deleted user ID from payment ledger rows while preserving financial audit invariants.
 */
@Component("paymentUserEventConsumer")
public class UserEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(UserEventConsumer.class);

    private final PaymentTransactionRepository paymentTransactionRepository;

    public UserEventConsumer(PaymentTransactionRepository paymentTransactionRepository) {
        this.paymentTransactionRepository = paymentTransactionRepository;
    }

    @KafkaListener(topics = KafkaTopics.USER_EVENTS, groupId = "payment-user-group")
    @Transactional
    public void onUserEvent(EventEnvelope<?> envelope) {
        if (envelope == null || !"UserDeleted".equalsIgnoreCase(envelope.getEventType())) {
            return;
        }
        Object rawPayload = envelope.getPayload();
        if (!(rawPayload instanceof Map<?, ?> payload)) {
            return;
        }
        Object rawUserId = payload.get("userId");
        String userId = rawUserId != null ? rawUserId.toString() : null;
        if (userId == null || userId.isBlank()) {
            return;
        }

        int anonymizedTransactions = paymentTransactionRepository.anonymizeUserById(userId);
        log.info("Anonymized userId={} in payment-service: transactions={}", userId, anonymizedTransactions);
    }
}
