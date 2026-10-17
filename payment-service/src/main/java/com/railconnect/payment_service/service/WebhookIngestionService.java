package com.railconnect.payment_service.service;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.domain.state.PaymentStateMachine;
import com.railconnect.payment_service.domain.state.RefundStateMachine;
import com.railconnect.payment_service.entity.PaymentRefund;
import com.railconnect.payment_service.entity.PaymentTransaction;
import com.railconnect.payment_service.entity.WebhookEvent;
import com.railconnect.payment_service.exception.InvalidWebhookSignatureException;
import com.railconnect.payment_service.provider.NormalizedWebhookEvent;
import com.railconnect.payment_service.provider.PaymentProvider;
import com.railconnect.payment_service.provider.PaymentProviderRegistry;
import com.railconnect.payment_service.repository.PaymentRefundRepository;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import com.railconnect.payment_service.repository.WebhookEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

@Service
public class WebhookIngestionService {

    private static final Logger log = LoggerFactory.getLogger(WebhookIngestionService.class);

    private final PaymentProviderRegistry providerRegistry;
    private final WebhookEventRepository webhookEventRepository;
    private final PaymentTransactionRepository transactionRepository;
    private final PaymentRefundRepository refundRepository;
    private final PaymentOutboxService outboxService;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public WebhookIngestionService(PaymentProviderRegistry providerRegistry,
                                   WebhookEventRepository webhookEventRepository,
                                   PaymentTransactionRepository transactionRepository,
                                   PaymentRefundRepository refundRepository,
                                   PaymentOutboxService outboxService,
                                   KafkaTemplate<String, Object> kafkaTemplate) {
        this.providerRegistry = providerRegistry;
        this.webhookEventRepository = webhookEventRepository;
        this.transactionRepository = transactionRepository;
        this.refundRepository = refundRepository;
        this.outboxService = outboxService;
        this.kafkaTemplate = kafkaTemplate;
    }

    /**
     * Ingests a raw webhook payload, verifies HMAC signature, deduplicates at DB level,
     * and queues for processing.
     */
    @Transactional
    public String ingestWebhook(String providerCode, byte[] payload, Map<String, String> headers) {
        PaymentProvider provider = providerRegistry.getProvider(providerCode);

        // Verify cryptographic signature
        boolean valid = provider.verifyWebhookSignature(payload, headers);
        if (!valid) {
            log.warn("Invalid webhook signature received for provider {}", providerCode);
            throw new InvalidWebhookSignatureException(providerCode);
        }

        // Parse normalized webhook event
        NormalizedWebhookEvent normEvent = provider.parseWebhookEvent(payload, headers);

        // Deduplication check
        Optional<WebhookEvent> existing = webhookEventRepository.findByProviderAndProviderEventId(
                provider.getProviderType().name(), normEvent.getProviderEventId());
        if (existing.isPresent()) {
            log.info("Duplicate webhook event ignored: provider={}, eventId={}",
                    provider.getProviderType().name(), normEvent.getProviderEventId());
            return "DUPLICATE";
        }

        WebhookEvent webhookEvent = new WebhookEvent();
        webhookEvent.setProvider(provider.getProviderType().name());
        webhookEvent.setProviderEventId(normEvent.getProviderEventId());
        webhookEvent.setEventType(normEvent.getEventType());
        webhookEvent.setRawPayload(normEvent.getRawPayload());
        webhookEvent.setSignatureValid(true);
        webhookEvent.setProcessed(false);
        webhookEvent.setReceivedAt(Instant.now());

        try {
            webhookEventRepository.saveAndFlush(webhookEvent);
        } catch (DataIntegrityViolationException ex) {
            log.info("Concurrent duplicate webhook event caught by UNIQUE constraint: provider={}, eventId={}",
                    provider.getProviderType().name(), normEvent.getProviderEventId());
            return "DUPLICATE";
        }

        // Forward to Kafka for decoupled processing or process synchronously
        try {
            if (kafkaTemplate != null) {
                kafkaTemplate.send(KafkaTopics.PAYMENT_WEBHOOK_EVENTS, webhookEvent.getId(), webhookEvent.getId());
            } else {
                processWebhookEvent(webhookEvent.getId());
            }
        } catch (Exception ex) {
            log.warn("Failed to publish webhook event to Kafka, processing synchronously: {}", ex.getMessage());
            processWebhookEvent(webhookEvent.getId());
        }

        return "ACCEPTED";
    }

    /**
     * Applies normalized webhook transitions to PaymentTransaction and PaymentRefund entities.
     */
    @Transactional
    public void processWebhookEvent(String webhookEventId) {
        WebhookEvent webhookEvent = webhookEventRepository.findById(webhookEventId).orElse(null);
        if (webhookEvent == null || webhookEvent.isProcessed()) {
            return;
        }

        try {
            PaymentProvider provider = providerRegistry.getProvider(webhookEvent.getProvider());
            NormalizedWebhookEvent event = provider.parseWebhookEvent(
                    null, Map.of()
            ); // parses from stored rawPayload or reconstructed

            String providerTxId = event.getProviderTransactionId();
            if (providerTxId == null && webhookEvent.getRawPayload() != null) {
                providerTxId = extractProviderTxId(webhookEvent.getRawPayload());
            }

            PaymentTransaction tx = null;
            if (providerTxId != null) {
                tx = transactionRepository.findByProviderTransactionId(providerTxId).orElse(null);
            }

            // Fallback: search by internal transactionId from metadata
            if (tx == null && webhookEvent.getRawPayload() != null) {
                String txId = extractInternalTxId(webhookEvent.getRawPayload());
                if (txId != null) {
                    tx = transactionRepository.findById(txId).orElse(null);
                }
            }

            if (tx != null) {
                // Apply Payment status transition
                if (event.getPaymentStatus() != null && event.getPaymentStatus() != tx.getStatus()) {
                    PaymentStatus target = event.getPaymentStatus();
                    PaymentStatus newStatus = PaymentStateMachine.transition(tx.getStatus(), target);
                    tx.setStatus(newStatus);

                    if (newStatus == PaymentStatus.CAPTURED) {
                        BigDecimal captured = event.getAmount() != null ? event.getAmount() : tx.getAmount();
                        tx.setCapturedAmount(captured);
                        outboxService.enqueueEvent("PaymentTransaction", tx.getId(), "PaymentSucceeded", Map.of(
                                "transactionId", tx.getId(),
                                "bookingId", tx.getBookingId(),
                                "pnr", tx.getPnr(),
                                "amount", tx.getAmount(),
                                "currency", tx.getCurrency(),
                                "provider", tx.getProvider()
                        ));
                    } else if (newStatus == PaymentStatus.FAILED) {
                        outboxService.enqueueEvent("PaymentTransaction", tx.getId(), "PaymentFailed", Map.of(
                                "transactionId", tx.getId(),
                                "bookingId", tx.getBookingId(),
                                "pnr", tx.getPnr(),
                                "amount", tx.getAmount(),
                                "reason", "Payment rejected by provider"
                        ));
                    }
                    tx.setUpdatedAt(Instant.now());
                    transactionRepository.save(tx);
                }

                // Apply Refund status transition if present
                if (event.getRefundStatus() != null && event.getProviderRefundId() != null) {
                    PaymentRefund refund = refundRepository.findByProviderRefundId(event.getProviderRefundId())
                            .orElse(null);

                    if (refund != null) {
                        RefundStatus newRefStatus = RefundStateMachine.transition(refund.getStatus(), event.getRefundStatus());
                        refund.setStatus(newRefStatus);

                        if (newRefStatus == RefundStatus.REFUND_COMPLETED) {
                            refund.setCompletedAt(Instant.now());
                            BigDecimal totalRefunded = (tx.getRefundedAmount() != null ? tx.getRefundedAmount() : BigDecimal.ZERO)
                                    .add(refund.getAmount());
                            tx.setRefundedAmount(totalRefunded);

                            BigDecimal cap = tx.getCapturedAmount() != null ? tx.getCapturedAmount() : tx.getAmount();
                            if (totalRefunded.compareTo(cap) >= 0) {
                                tx.setStatus(PaymentStatus.REFUNDED);
                            } else {
                                tx.setStatus(PaymentStatus.PARTIALLY_REFUNDED);
                            }
                            tx.setUpdatedAt(Instant.now());
                            transactionRepository.save(tx);

                            outboxService.enqueueEvent("PaymentRefund", refund.getId(), "RefundCompleted", Map.of(
                                    "refundId", refund.getId(),
                                    "transactionId", tx.getId(),
                                    "bookingId", tx.getBookingId(),
                                    "pnr", tx.getPnr(),
                                    "refundedAmount", refund.getAmount(),
                                    "totalRefunded", totalRefunded
                            ));
                        }
                        refundRepository.save(refund);
                    }
                }
            }

            webhookEvent.setProcessed(true);
            webhookEvent.setProcessedAt(Instant.now());
            webhookEventRepository.save(webhookEvent);
        } catch (Exception ex) {
            log.error("Failed to process webhook event {}: {}", webhookEventId, ex.getMessage(), ex);
            webhookEvent.setFailureReason(ex.getMessage());
            webhookEventRepository.save(webhookEvent);
        }
    }

    private String extractProviderTxId(Map<String, Object> payload) {
        if (payload.containsKey("id")) {
            return String.valueOf(payload.get("id"));
        }
        return null;
    }

    private String extractInternalTxId(Map<String, Object> payload) {
        if (payload.containsKey("notes") && payload.get("notes") instanceof Map<?, ?> notes) {
            return (String) notes.get("transactionId");
        }
        if (payload.containsKey("metadata") && payload.get("metadata") instanceof Map<?, ?> metadata) {
            return (String) metadata.get("transactionId");
        }
        return null;
    }
}
