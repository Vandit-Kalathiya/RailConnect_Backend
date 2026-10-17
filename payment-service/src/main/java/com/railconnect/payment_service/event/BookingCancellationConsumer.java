package com.railconnect.payment_service.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.common.event.EventEnvelope;
import com.railconnect.payment_service.dto.RefundRequest;
import com.railconnect.payment_service.entity.PaymentTransaction;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import com.railconnect.payment_service.service.RefundOrchestrator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Kafka listener that triggers automated refunds when a booking is cancelled.
 */
@Component
public class BookingCancellationConsumer {

    private static final Logger log = LoggerFactory.getLogger(BookingCancellationConsumer.class);

    private final RefundOrchestrator refundOrchestrator;
    private final PaymentTransactionRepository transactionRepository;
    private final ObjectMapper objectMapper;

    public BookingCancellationConsumer(RefundOrchestrator refundOrchestrator,
                                     PaymentTransactionRepository transactionRepository,
                                     ObjectMapper objectMapper) {
        this.refundOrchestrator = refundOrchestrator;
        this.transactionRepository = transactionRepository;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = KafkaTopics.BOOKING_EVENTS, groupId = "payment-booking-cancellation-group")
    public void onBookingEvent(EventEnvelope<?> envelope) {
        if (!"BookingCancelled".equalsIgnoreCase(envelope.getEventType())) {
            return;
        }

        log.info("Processing BookingCancelled event: id={}", envelope.getEventId());

        try {
            Object rawPayload = envelope.getPayload();
            if (rawPayload == null) return;

            Map<?, ?> payload = (rawPayload instanceof Map<?, ?> map)
                    ? map
                    : objectMapper.convertValue(rawPayload, Map.class);

            String pnr = (String) payload.get("pnr");

            Object refundAmtObj = payload.get("refundAmount");
            BigDecimal refundAmount = null;
            if (refundAmtObj != null) {
                refundAmount = new BigDecimal(refundAmtObj.toString());
            }

            // Find successful transaction for this PNR
            PaymentTransaction tx = transactionRepository.findByPnr(pnr).stream()
                    .filter(t -> t.getStatus() != null && t.getStatus().canRefund())
                    .findFirst()
                    .orElse(null);

            if (tx == null) {
                log.warn("No refundable payment transaction found for cancelled booking PNR: {}", pnr);
                return;
            }

            if (refundAmount == null || refundAmount.compareTo(BigDecimal.ZERO) <= 0) {
                refundAmount = tx.getCapturedAmount() != null ? tx.getCapturedAmount() : tx.getAmount();
            }

            RefundRequest req = new RefundRequest();
            req.setPaymentId(tx.getId());
            req.setPnr(pnr);
            req.setAmount(refundAmount);
            req.setReason("Booking Cancelled");

            refundOrchestrator.requestRefund(req, "BOOKING_SERVICE", envelope.getEventId());
            log.info("Successfully triggered refund for cancelled booking PNR: {}", pnr);
        } catch (Exception ex) {
            log.error("Failed to process refund for BookingCancelled event {}: {}", envelope.getEventId(), ex.getMessage(), ex);
        }
    }
}
