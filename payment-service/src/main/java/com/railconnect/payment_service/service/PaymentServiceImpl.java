package com.railconnect.payment_service.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.common.exception.BusinessRuleException;
import com.railconnect.common.exception.ResourceNotFoundException;
import com.railconnect.payment_service.dto.InitiatePaymentRequest;
import com.railconnect.payment_service.dto.InitiatePaymentResponse;
import com.railconnect.payment_service.dto.PaymentDto;
import com.railconnect.payment_service.dto.RefundDto;
import com.railconnect.payment_service.dto.RefundRequest;
import com.railconnect.payment_service.dto.VerifyPaymentRequest;
import com.railconnect.payment_service.dto.WebhookPayload;
import com.railconnect.payment_service.entity.Payment;
import com.railconnect.payment_service.entity.PaymentWebhook;
import com.railconnect.payment_service.entity.Refund;
import com.railconnect.payment_service.event.PaymentEventPublisher;
import com.railconnect.payment_service.repository.PaymentRepository;
import com.railconnect.payment_service.repository.PaymentWebhookRepository;
import com.railconnect.payment_service.repository.RefundRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final PaymentWebhookRepository webhookRepository;
    private final PaymentGatewayAdapter gatewayAdapter;
    private final PaymentEventPublisher eventPublisher;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PaymentServiceImpl(PaymentRepository paymentRepository,
                              RefundRepository refundRepository,
                              PaymentWebhookRepository webhookRepository,
                              PaymentGatewayAdapter gatewayAdapter,
                              PaymentEventPublisher eventPublisher) {
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.webhookRepository = webhookRepository;
        this.gatewayAdapter = gatewayAdapter;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public InitiatePaymentResponse initiatePayment(String userId, InitiatePaymentRequest request) {
        // Idempotency check
        if (request.getIdempotencyKey() != null && !request.getIdempotencyKey().isBlank()) {
            Optional<Payment> existing = paymentRepository.findByIdempotencyKey(request.getIdempotencyKey());
            if (existing.isPresent()) {
                Payment p = existing.get();
                return new InitiatePaymentResponse(
                        p.getId(),
                        p.getBookingId(),
                        p.getPnr(),
                        p.getAmount(),
                        p.getCurrency(),
                        p.getPaymentGateway(),
                        p.getGatewayOrderId(),
                        p.getStatus()
                );
            }
        }

        String paymentId = UUID.randomUUID().toString();
        String gatewayOrderId = gatewayAdapter.createOrder(paymentId, request.getAmount(), request.getCurrency());

        Payment payment = new Payment(
                paymentId,
                request.getBookingId(),
                request.getPnr(),
                userId,
                request.getAmount(),
                request.getCurrency(),
                request.getPaymentGateway(),
                "INITIATED",
                request.getIdempotencyKey()
        );
        payment.setGatewayOrderId(gatewayOrderId);

        Payment saved = paymentRepository.save(payment);

        InitiatePaymentResponse response = new InitiatePaymentResponse(
                saved.getId(),
                saved.getBookingId(),
                saved.getPnr(),
                saved.getAmount(),
                saved.getCurrency(),
                saved.getPaymentGateway(),
                saved.getGatewayOrderId(),
                saved.getStatus()
        );

        eventPublisher.publishPaymentInitiated(saved.getId(), response);
        return response;
    }

    @Override
    @Transactional
    public PaymentDto verifyPayment(String userId, VerifyPaymentRequest request) {
        Payment payment = paymentRepository.findById(request.getPaymentId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment", "id", request.getPaymentId()));

        boolean isValid = gatewayAdapter.verifyPaymentSignature(
                payment.getId(), request.getGatewayPaymentId(), request.getGatewaySignature()
        );

        if (isValid) {
            payment.setStatus("SUCCESS");
            payment.setGatewayPaymentId(request.getGatewayPaymentId());
            payment.setUpdatedAt(Instant.now());
            Payment updated = paymentRepository.save(payment);

            PaymentDto dto = mapToDto(updated);
            eventPublisher.publishPaymentSucceeded(payment.getPnr(), dto);
            return dto;
        } else {
            payment.setStatus("FAILED");
            payment.setUpdatedAt(Instant.now());
            Payment updated = paymentRepository.save(payment);

            PaymentDto dto = mapToDto(updated);
            eventPublisher.publishPaymentFailed(payment.getPnr(), dto);
            throw new BusinessRuleException("Payment signature verification failed");
        }
    }

    @Override
    @Transactional
    public RefundDto processRefund(RefundRequest request) {
        Payment payment = paymentRepository.findById(request.getPaymentId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment", "id", request.getPaymentId()));

        if (!"SUCCESS".equalsIgnoreCase(payment.getStatus())) {
            throw new BusinessRuleException("Only successful payments can be refunded");
        }

        String refundId = UUID.randomUUID().toString();
        String gatewayRefundId = gatewayAdapter.processRefund(payment.getGatewayPaymentId(), request.getAmount(), request.getReason());

        Refund refund = new Refund(
                refundId,
                payment,
                payment.getBookingId(),
                payment.getPnr(),
                request.getAmount(),
                gatewayRefundId,
                request.getReason(),
                "COMPLETED"
        );
        Refund savedRefund = refundRepository.save(refund);

        payment.setStatus("REFUNDED");
        payment.setUpdatedAt(Instant.now());
        paymentRepository.save(payment);

        RefundDto dto = new RefundDto(
                savedRefund.getId(),
                savedRefund.getPayment().getId(),
                savedRefund.getBookingId(),
                savedRefund.getPnr(),
                savedRefund.getAmount(),
                savedRefund.getGatewayRefundId(),
                savedRefund.getReason(),
                savedRefund.getStatus(),
                savedRefund.getCreatedAt()
        );

        eventPublisher.publishRefundCompleted(refundId, dto);
        return dto;
    }

    @Override
    @Transactional
    public void handleWebhook(WebhookPayload webhookPayload) {
        if (webhookRepository.existsByEventId(webhookPayload.getEventId())) {
            return; // Duplicate webhook event, idempotent ignore
        }

        try {
            String rawJson = objectMapper.writeValueAsString(webhookPayload.getData());
            PaymentWebhook webhook = new PaymentWebhook(
                    UUID.randomUUID().toString(),
                    webhookPayload.getEventId(),
                    webhookPayload.getGateway(),
                    rawJson,
                    true
            );
            webhookRepository.save(webhook);

            if ("payment.captured".equalsIgnoreCase(webhookPayload.getEventType()) || "charge.successful".equalsIgnoreCase(webhookPayload.getEventType())) {
                String orderId = (String) webhookPayload.getData().get("order_id");
                if (orderId != null) {
                    paymentRepository.findByGatewayOrderId(orderId).ifPresent(p -> {
                        p.setStatus("SUCCESS");
                        p.setUpdatedAt(Instant.now());
                        paymentRepository.save(p);
                        eventPublisher.publishPaymentSucceeded(p.getPnr(), mapToDto(p));
                    });
                }
            }
        } catch (Exception e) {
            throw new BusinessRuleException("Failed to process webhook: " + e.getMessage());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentDto getPaymentById(String id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", "id", id));
        return mapToDto(payment);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PaymentDto> getPaymentsByBookingId(String bookingId) {
        return paymentRepository.findByBookingId(bookingId).stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    private PaymentDto mapToDto(Payment payment) {
        return new PaymentDto(
                payment.getId(),
                payment.getBookingId(),
                payment.getPnr(),
                payment.getUserId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getPaymentGateway(),
                payment.getGatewayOrderId(),
                payment.getGatewayPaymentId(),
                payment.getStatus(),
                payment.getPaymentMethod(),
                payment.getCreatedAt(),
                payment.getUpdatedAt()
        );
    }
}
