package com.railconnect.payment_service.service;

import com.railconnect.payment_service.entity.PaymentOutbox;
import com.railconnect.payment_service.repository.PaymentOutboxRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Service to record outbox events transactionally with financial operations.
 */
@Service
public class PaymentOutboxService {

    private final PaymentOutboxRepository outboxRepository;

    public PaymentOutboxService(PaymentOutboxRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    /**
     * Enqueues an outbox event within the current ongoing transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueEvent(String aggregateType, String aggregateId, String eventType, Map<String, Object> payload) {
        PaymentOutbox outbox = new PaymentOutbox();
        outbox.setAggregateType(aggregateType);
        outbox.setAggregateId(aggregateId);
        outbox.setEventType(eventType);
        outbox.setPayload(payload);
        outboxRepository.save(outbox);
    }
}
