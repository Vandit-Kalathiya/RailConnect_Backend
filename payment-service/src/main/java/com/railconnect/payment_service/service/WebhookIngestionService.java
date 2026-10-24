package com.railconnect.payment_service.service;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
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
    private final ObjectMapper objectMapper;

    /**
     * Primary constructor. Annotated explicitly because a second (test-facing) constructor exists,
     * so Spring cannot infer which one to use.
     */
    @org.springframework.beans.factory.annotation.Autowired
    public WebhookIngestionService(PaymentProviderRegistry providerRegistry,
                                   WebhookEventRepository webhookEventRepository,
                                   PaymentTransactionRepository transactionRepository,
                                   PaymentRefundRepository refundRepository,
                                   PaymentOutboxService outboxService,
                                   KafkaTemplate<String, Object> kafkaTemplate,
                                   ObjectMapper objectMapper) {
        this.providerRegistry = providerRegistry;
        this.webhookEventRepository = webhookEventRepository;
        this.transactionRepository = transactionRepository;
        this.refundRepository = refundRepository;
        this.outboxService = outboxService;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * Convenience constructor for callers that do not need payload re-serialisation.
     *
     * <p>Falls back to a default {@link ObjectMapper}, which is sufficient because the mapper is
     * only used to round-trip the already-parsed webhook map.
     */
    public WebhookIngestionService(PaymentProviderRegistry providerRegistry,
                                   WebhookEventRepository webhookEventRepository,
                                   PaymentTransactionRepository transactionRepository,
                                   PaymentRefundRepository refundRepository,
                                   PaymentOutboxService outboxService,
                                   KafkaTemplate<String, Object> kafkaTemplate) {
        this(providerRegistry, webhookEventRepository, transactionRepository, refundRepository,
                outboxService, kafkaTemplate, new ObjectMapper());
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

            // Re-parse the stored raw payload. Parsing a null body (as this previously did) threw
            // for every event, so no webhook ever advanced a transaction.
            NormalizedWebhookEvent event = parseStoredEvent(provider, webhookEvent);
            if (event == null) {
                webhookEvent.setProcessed(true);
                webhookEvent.setProcessedAt(Instant.now());
                webhookEvent.setFailureReason("Unparseable stored payload");
                webhookEventRepository.save(webhookEvent);
                return;
            }

            PaymentTransaction tx = resolveTransaction(event, webhookEvent);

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

    /**
     * Re-serialises the stored raw payload and hands it back to the provider parser.
     *
     * <p>Webhook signature verification does not apply here: the payload was already verified and
     * persisted during {@link #ingestWebhook}, and re-verifying would require the original headers,
     * which are intentionally not stored.
     *
     * @return the parsed event, or null when the stored payload cannot be read.
     */
    private NormalizedWebhookEvent parseStoredEvent(PaymentProvider provider, WebhookEvent webhookEvent) {
        Map<String, Object> raw = webhookEvent.getRawPayload();
        if (raw == null || raw.isEmpty()) {
            log.warn("Webhook event {} has no stored payload to process", webhookEvent.getId());
            return null;
        }
        try {
            byte[] payload = objectMapper.writeValueAsBytes(raw);
            return provider.parseWebhookEvent(payload, Map.of());
        } catch (Exception e) {
            log.error("Failed to re-parse stored webhook payload for event {}: {}",
                    webhookEvent.getId(), e.getMessage());
            return null;
        }
    }

    /**
     * Resolves the transaction a webhook refers to.
     *
     * <p>Providers identify payments differently from the order stored on the transaction, so this
     * tries, in order: the provider transaction id, the id embedded in provider metadata/notes,
     * then a raw scan of the payload for any value matching a known transaction.
     */
    private PaymentTransaction resolveTransaction(NormalizedWebhookEvent event,
                                                  WebhookEvent webhookEvent) {
        if (event.getProviderTransactionId() != null) {
            PaymentTransaction tx = transactionRepository
                    .findByProviderTransactionId(event.getProviderTransactionId())
                    .orElse(null);
            if (tx != null) {
                return tx;
            }
        }

        Map<String, Object> raw = webhookEvent.getRawPayload();
        if (raw == null) {
            return null;
        }

        // Razorpay: notes.transactionId. Cashfree: order_tags.transactionId.
        String internalId = extractInternalTxId(raw);
        if (internalId != null) {
            PaymentTransaction tx = transactionRepository.findById(internalId).orElse(null);
            if (tx != null) {
                return tx;
            }
        }

        // Cashfree orders are keyed by order_id, which the transaction already stores; a webhook
        // for a refund carries order_id under the refund entity instead.
        String orderId = extractOrderId(raw);
        if (orderId != null) {
            return transactionRepository.findByProviderTransactionId(orderId).orElse(null);
        }
        return null;
    }

    /** Digs {@code transactionId} out of Razorpay notes or Cashfree order_tags. */
    private String extractInternalTxId(Map<String, Object> payload) {
        String direct = findNestedString(payload, "transactionId");
        if (direct != null) {
            return direct;
        }
        return findNestedString(payload, "metadata");
    }

    /** Digs an {@code order_id} out of a nested webhook payload. */
    private String extractOrderId(Map<String, Object> payload) {
        return findNestedString(payload, "order_id");
    }

    /**
     * Breadth-first search for the first non-blank string value stored under {@code key} at any
     * depth. Bounded to avoid pathological payloads.
     */
    private String findNestedString(Map<String, Object> payload, String key) {
        Deque<Object> queue = new ArrayDeque<>();
        queue.add(payload);
        int visited = 0;
        while (!queue.isEmpty() && visited < 200) {
            Object current = queue.poll();
            visited++;
            if (current instanceof Map<?, ?> map) {
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    String k = String.valueOf(entry.getKey());
                    Object v = entry.getValue();
                    if (key.equals(k) && v instanceof String s && !s.isBlank()) {
                        return s;
                    }
                    if (v instanceof Map<?, ?> || v instanceof List<?>) {
                        queue.add(v);
                    }
                }
            } else if (current instanceof List<?> list) {
                queue.addAll(list);
            }
        }
        return null;
    }
}
