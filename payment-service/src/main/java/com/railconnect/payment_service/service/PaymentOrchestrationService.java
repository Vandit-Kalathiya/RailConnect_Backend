package com.railconnect.payment_service.service;

import com.railconnect.payment_service.config.PaymentProviderProperties;
import com.railconnect.payment_service.domain.PaymentMethodType;
import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.money.MoneyUtils;
import com.railconnect.payment_service.domain.state.PaymentStateMachine;
import com.railconnect.payment_service.dto.InitiatePaymentRequest;
import com.railconnect.payment_service.dto.InitiatePaymentResponse;
import com.railconnect.payment_service.dto.PaymentDto;
import com.railconnect.payment_service.dto.VerifyPaymentRequest;
import com.railconnect.payment_service.entity.PaymentTransaction;
import com.railconnect.payment_service.exception.IdempotencyKeyRequiredException;
import com.railconnect.payment_service.exception.PaymentNotFoundException;
import com.railconnect.payment_service.provider.CashfreePaymentProvider;
import com.railconnect.payment_service.provider.NormalizedCaptureRequest;
import com.railconnect.payment_service.provider.NormalizedCaptureResult;
import com.railconnect.payment_service.provider.NormalizedPaymentRequest;
import com.railconnect.payment_service.provider.NormalizedPaymentResult;
import com.railconnect.payment_service.provider.NormalizedTransactionStatus;
import com.railconnect.payment_service.provider.PaymentProvider;
import com.railconnect.payment_service.provider.PaymentProviderRegistry;
import com.railconnect.payment_service.provider.ProviderCapabilities;
import com.railconnect.payment_service.provider.RazorpayPaymentProvider;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

/**
 * Orchestrates the payment lifecycle across providers.
 *
 * <p>Verification is provider-specific and always authoritative:
 * <ul>
 *   <li><b>Razorpay</b> — the checkout signature is verified with the key secret
 *       ({@code HMAC-SHA256(order_id|payment_id)}). Only then is the payment captured (in
 *       {@code MANUAL} capture mode) or fetched, and the resulting status is applied.</li>
 *   <li><b>Cashfree</b> — there is no client signature. The order is looked up server-side at
 *       Cashfree and the returned {@code order_status} is applied. A client claim of success is
 *       never trusted on its own.</li>
 * </ul>
 */
@Service
public class PaymentOrchestrationService {

    private static final Logger log = LoggerFactory.getLogger(PaymentOrchestrationService.class);

    private final PaymentTransactionRepository transactionRepository;
    private final PaymentProviderRegistry providerRegistry;
    private final IdempotencyService idempotencyService;
    private final PaymentOutboxService outboxService;
    private final PaymentProviderProperties properties;

    /**
     * Primary constructor. Annotated explicitly because a second (test-facing) constructor exists,
     * so Spring cannot infer which one to use.
     */
    @org.springframework.beans.factory.annotation.Autowired
    public PaymentOrchestrationService(PaymentTransactionRepository transactionRepository,
                                       PaymentProviderRegistry providerRegistry,
                                       IdempotencyService idempotencyService,
                                       PaymentOutboxService outboxService,
                                       PaymentProviderProperties properties) {
        this.transactionRepository = transactionRepository;
        this.providerRegistry = providerRegistry;
        this.idempotencyService = idempotencyService;
        this.outboxService = outboxService;
        this.properties = properties;
    }

    public PaymentOrchestrationService(PaymentTransactionRepository transactionRepository,
                                       PaymentProviderRegistry providerRegistry,
                                       IdempotencyService idempotencyService,
                                       PaymentOutboxService outboxService) {
        this(transactionRepository, providerRegistry, idempotencyService, outboxService, null);
    }

    // ─── Initiation ───────────────────────────────────────────────────────────

    /**
     * Creates a provider order/session with full idempotency and validation.
     */
    @Transactional
    public InitiatePaymentResponse initiatePayment(InitiatePaymentRequest request,
                                                   String headerIdempotencyKey,
                                                   String userId) {
        String idempotencyKey = (headerIdempotencyKey != null && !headerIdempotencyKey.isBlank())
                ? headerIdempotencyKey
                : request.getIdempotencyKey();

        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IdempotencyKeyRequiredException("Payment initiation requires an Idempotency-Key header");
        }

        // Canonical hash of the critical request parameters.
        String requestHash = IdempotencyService.computeHash(String.format("%s:%s:%s:%s:%s",
                request.getBookingId(),
                request.getPnr(),
                request.getAmount(),
                request.getCurrency(),
                request.getPaymentGateway()));

        IdempotencyService.AcquireResult acquireResult =
                idempotencyService.acquireOrReplay(idempotencyKey, requestHash);
        if (acquireResult.status() == IdempotencyService.AcquireStatus.REPLAY
                && acquireResult.cachedResponse() != null) {
            log.info("Returning replayed response for idempotency key: {}", idempotencyKey);
            return (InitiatePaymentResponse) acquireResult.cachedResponse();
        }

        String currency = request.getCurrency() != null
                ? request.getCurrency().toUpperCase(Locale.ROOT) : "INR";
        MoneyUtils.validateAmount(request.getAmount(), currency);

        PaymentProvider provider = providerRegistry.getProvider(request.getPaymentGateway());
        ProviderCapabilities capabilities = provider.getCapabilities();
        if (!capabilities.supportsCurrency(currency)) {
            throw new IllegalArgumentException(
                    "Currency " + currency + " is not supported by " + provider.getProviderType());
        }

        PaymentMethodType methodType = parseMethodType(request.getPaymentMethod());

        PaymentTransaction tx = new PaymentTransaction();
        tx.setId(UUID.randomUUID().toString());
        tx.setBookingId(request.getBookingId());
        tx.setPnr(request.getPnr());
        tx.setUserId(userId != null ? userId : "ANONYMOUS");
        tx.setAmount(request.getAmount());
        tx.setCurrency(currency);
        tx.setProvider(provider.getProviderType().name());
        tx.setStatus(PaymentStatus.INITIATED);
        tx.setPaymentMethodType(methodType);
        tx.setIdempotencyKey(idempotencyKey);
        tx.setCreatedAt(Instant.now());
        tx.setUpdatedAt(Instant.now());

        // Must flush before calling the provider: ProviderLogService.logCall() uses
        // Propagation.REQUIRES_NEW (separate connection) and inserts a provider_log row with a FK
        // to payment_transactions, so the row must physically exist first.
        transactionRepository.saveAndFlush(tx);

        outboxService.enqueueEvent("PaymentTransaction", tx.getId(), "PaymentInitiated", Map.of(
                "transactionId", tx.getId(),
                "bookingId", tx.getBookingId(),
                "pnr", tx.getPnr(),
                "amount", tx.getAmount(),
                "currency", tx.getCurrency(),
                "provider", tx.getProvider()
        ));

        NormalizedPaymentRequest normReq = new NormalizedPaymentRequest(
                tx.getBookingId(),
                tx.getId(),
                tx.getAmount(),
                tx.getCurrency(),
                methodType,
                idempotencyKey,
                tx.getPnr(),
                request.getCustomerName(),
                request.getCustomerEmail(),
                request.getCustomerPhone(),
                request.getNotifyUrl()
        );

        NormalizedPaymentResult result;
        try {
            result = provider.initiatePayment(normReq);
        } catch (Exception ex) {
            idempotencyService.release(idempotencyKey);
            tx.setStatus(PaymentStatus.FAILED);
            tx.setUpdatedAt(Instant.now());
            transactionRepository.save(tx);
            throw ex;
        }

        PaymentStatus nextStatus = result.getPaymentStatus() != null
                ? result.getPaymentStatus() : PaymentStatus.PENDING;
        tx.setStatus(PaymentStateMachine.transition(tx.getStatus(), nextStatus));
        tx.setProviderTransactionId(result.getProviderTransactionId());
        tx.setUpdatedAt(Instant.now());
        transactionRepository.save(tx);

        InitiatePaymentResponse response = buildInitiateResponse(tx, result);
        idempotencyService.complete(idempotencyKey, requestHash, response);
        return response;
    }

    /**
     * Assembles the client-facing session payload.
     *
     * <p>Only public, non-secret values are exposed: the Razorpay key id (designed for browser use)
     * and the Cashfree payment session id. Neither can be used to forge a captured payment.
     */
    private InitiatePaymentResponse buildInitiateResponse(PaymentTransaction tx,
                                                          NormalizedPaymentResult result) {
        String providerName = tx.getProvider();
        String keyId = null;
        String paymentSessionId = null;
        String checkoutMode = null;
        boolean manualCapture = false;

        if ("RAZORPAY".equalsIgnoreCase(providerName)) {
            if (properties != null && properties.getRazorpay() != null) {
                keyId = properties.getRazorpay().getKeyId();
                manualCapture = !properties.getRazorpay().isAutoCapture();
            }
        } else if ("CASHFREE".equalsIgnoreCase(providerName)) {
            paymentSessionId = result.getClientToken();
            if (properties != null && properties.getCashfree() != null) {
                checkoutMode = properties.getCashfree().getSdkMode();
            }
        }

        // The payment window is derived from the same TTL the expiry sweeper uses, so the
        // client's countdown and the server's deadline are guaranteed to agree.
        long windowSeconds = properties != null ? properties.getExpiryTtlMinutes() * 60 : 300;
        Instant windowStart = tx.getCreatedAt() != null ? tx.getCreatedAt() : Instant.now();
        Instant expiresAt = windowStart.plusSeconds(windowSeconds);

        return InitiatePaymentResponse.builder()
                .paymentId(tx.getId())
                .bookingId(tx.getBookingId())
                .pnr(tx.getPnr())
                .amount(tx.getAmount())
                .currency(tx.getCurrency())
                .paymentGateway(providerName)
                .gatewayOrderId(result.getProviderTransactionId())
                .status(tx.getStatus().name())
                .keyId(keyId)
                .paymentSessionId(paymentSessionId)
                .checkoutMode(checkoutMode)
                .manualCapture(manualCapture)
                .paymentWindowSeconds(windowSeconds)
                .expiresAt(expiresAt)
                .build();
    }

    // ─── Verification ─────────────────────────────────────────────────────────

    /**
     * Verifies a payment and applies the authoritative provider outcome.
     *
     * <p>There is deliberately no test-mode shortcut: a payment is only marked {@code CAPTURED}
     * when the provider confirms it.
     */
    @Transactional
    public PaymentDto verifyPayment(String userId, VerifyPaymentRequest request) {
        PaymentTransaction tx = transactionRepository.findById(request.getPaymentId())
                .or(() -> transactionRepository.findByProviderTransactionId(request.getPaymentId()))
                .orElseThrow(() -> new PaymentNotFoundException(request.getPaymentId()));

        // Already settled — return the recorded truth rather than re-charging or re-capturing.
        if (tx.getStatus() == PaymentStatus.CAPTURED) {
            return toDto(tx);
        }

        PaymentProvider provider = providerRegistry.getProvider(tx.getProvider());
        String providerName = tx.getProvider().toUpperCase(Locale.ROOT);

        PaymentStatus resolved = "RAZORPAY".equals(providerName)
                ? verifyRazorpay(provider, tx, request)
                : verifyCashfree(provider, tx, request);

        if (resolved == PaymentStatus.FAILED) {
            PaymentStatus failed = PaymentStateMachine.transition(tx.getStatus(), PaymentStatus.FAILED);
            tx.setStatus(failed);
            tx.setUpdatedAt(Instant.now());
            PaymentTransaction saved = transactionRepository.save(tx);
            outboxService.enqueueEvent("PaymentTransaction", saved.getId(), "PaymentFailed", Map.of(
                    "transactionId", saved.getId(),
                    "bookingId", nullSafe(saved.getBookingId()),
                    "pnr", nullSafe(saved.getPnr()),
                    "amount", saved.getAmount(),
                    "reason", "Payment verification failed"
            ));
            throw new IllegalArgumentException("Payment verification failed");
        }

        if (resolved != PaymentStatus.CAPTURED) {
            // Not yet settled (still pending/authorized). Persist the observed status and let the
            // client keep polling or fall back to the webhook.
            PaymentStatus observed = PaymentStateMachine.transition(tx.getStatus(), resolved);
            tx.setStatus(observed);
            if (request.getGatewayPaymentId() != null && tx.getProviderTransactionId() == null) {
                tx.setProviderTransactionId(request.getGatewayPaymentId());
            }
            tx.setUpdatedAt(Instant.now());
            return toDto(transactionRepository.save(tx));
        }

        PaymentStatus captured = PaymentStateMachine.transition(tx.getStatus(), PaymentStatus.CAPTURED);
        tx.setStatus(captured);
        tx.setCapturedAmount(tx.getAmount());
        if (request.getGatewayPaymentId() != null) {
            tx.setProviderTransactionId(request.getGatewayPaymentId());
        }
        tx.setUpdatedAt(Instant.now());
        PaymentTransaction saved = transactionRepository.save(tx);

        outboxService.enqueueEvent("PaymentTransaction", saved.getId(), "PaymentSucceeded", Map.of(
                "transactionId", saved.getId(),
                "bookingId", nullSafe(saved.getBookingId()),
                "pnr", nullSafe(saved.getPnr()),
                "amount", saved.getAmount(),
                "currency", saved.getCurrency(),
                "provider", saved.getProvider(),
                "userId", nullSafe(saved.getUserId()),
                "providerTransactionId", nullSafe(saved.getProviderTransactionId())
        ));

        return toDto(saved);
    }

    /**
     * Razorpay verification: validate the checkout signature, then settle the payment.
     *
     * <p>In {@code MANUAL} capture mode the authorized payment is explicitly captured; in
     * {@code AUTO} mode the payment is fetched to confirm Razorpay already captured it.
     */
    private PaymentStatus verifyRazorpay(PaymentProvider provider, PaymentTransaction tx,
                                         VerifyPaymentRequest request) {
        if (!(provider instanceof RazorpayPaymentProvider razorpay)) {
            throw new IllegalStateException("RAZORPAY transaction is bound to an unexpected provider adapter");
        }

        String orderId = tx.getProviderTransactionId();
        String paymentId = request.getGatewayPaymentId();
        String signature = request.getGatewaySignature();

        if (paymentId == null || paymentId.isBlank()) {
            log.warn("Razorpay verification rejected for {}: missing gateway payment id", tx.getId());
            return PaymentStatus.FAILED;
        }

        boolean signatureValid = razorpay.verifyPaymentSignature(orderId, paymentId, signature);
        if (!signatureValid) {
            log.warn("Razorpay signature verification failed for transaction {}", tx.getId());
            return PaymentStatus.FAILED;
        }

        boolean manualCapture = properties != null && properties.getRazorpay() != null
                && !properties.getRazorpay().isAutoCapture();

        if (manualCapture) {
            try {
                NormalizedCaptureResult capture = razorpay.capturePayment(
                        new NormalizedCaptureRequest(paymentId, tx.getAmount(), tx.getCurrency(), null));
                if (!capture.isSuccessful()) {
                    log.warn("Razorpay capture returned non-success for {}", tx.getId());
                    return PaymentStatus.AUTHORIZED;
                }
                return PaymentStatus.CAPTURED;
            } catch (Exception e) {
                // The capture call may have failed because the payment was already captured
                // (e.g. the webhook won the race). Fall through to an authoritative fetch.
                log.warn("Razorpay capture call failed for {} ({}); fetching status instead",
                        tx.getId(), e.getMessage());
            }
        }

        try {
            NormalizedTransactionStatus status = razorpay.getTransactionStatus(paymentId);
            return status.getStatus() != null ? status.getStatus() : PaymentStatus.PENDING;
        } catch (Exception e) {
            log.error("Could not confirm Razorpay status for {}: {}", tx.getId(), e.getMessage());
            // The signature was valid, so the payment is genuine but not yet confirmed as captured.
            return PaymentStatus.AUTHORIZED;
        }
    }

    /**
     * Cashfree verification: no client signature exists, so the order is read back from Cashfree
     * and only a {@code PAID} order is treated as captured.
     */
    private PaymentStatus verifyCashfree(PaymentProvider provider, PaymentTransaction tx,
                                         VerifyPaymentRequest request) {
        String orderId = tx.getProviderTransactionId();
        if (orderId == null || orderId.isBlank()) {
            log.warn("Cashfree verification rejected for {}: no provider order id", tx.getId());
            return PaymentStatus.FAILED;
        }

        try {
            NormalizedTransactionStatus status = provider.getTransactionStatus(orderId);
            PaymentStatus resolved = status.getStatus() != null ? status.getStatus() : PaymentStatus.PENDING;

            // Guard against an amount mismatch between what we asked for and what was paid.
            if (resolved == PaymentStatus.CAPTURED
                    && status.getCapturedAmount() != null
                    && status.getCapturedAmount().compareTo(BigDecimal.ZERO) > 0
                    && tx.getAmount() != null
                    && status.getCapturedAmount().compareTo(tx.getAmount()) != 0) {
                log.error("Cashfree amount mismatch for {}: expected {}, provider reported {}",
                        tx.getId(), tx.getAmount(), status.getCapturedAmount());
                return PaymentStatus.FAILED;
            }
            return resolved;
        } catch (Exception e) {
            log.warn("Cashfree order lookup failed for {}: {}", tx.getId(), e.getMessage());
            return PaymentStatus.PENDING;
        }
    }

    // ─── Queries ──────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public PaymentDto getTransaction(String transactionId) {
        PaymentTransaction tx = transactionRepository.findById(transactionId)
                .or(() -> transactionRepository.findByProviderTransactionId(transactionId))
                .orElseThrow(() -> new PaymentNotFoundException(transactionId));
        return toDto(tx);
    }

    @Transactional(readOnly = true)
    public List<PaymentDto> getPaymentsByBookingId(String bookingId) {
        return transactionRepository.findByBookingId(bookingId).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<PaymentDto> getPaymentsByPnr(String pnr) {
        return transactionRepository.findByPnr(pnr).stream().map(this::toDto).toList();
    }

    public List<ProviderCapabilities> getAllCapabilities() {
        return providerRegistry.getAllProviders().stream()
                .map(PaymentProvider::getCapabilities)
                .toList();
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────

    private PaymentMethodType parseMethodType(String raw) {
        if (raw == null || raw.isBlank()) {
            return PaymentMethodType.OTHER;
        }
        try {
            return PaymentMethodType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return PaymentMethodType.OTHER;
        }
    }

    private PaymentDto toDto(PaymentTransaction tx) {
        PaymentDto dto = new PaymentDto();
        dto.setId(tx.getId());
        dto.setBookingId(tx.getBookingId());
        dto.setPnr(tx.getPnr());
        dto.setUserId(tx.getUserId());
        dto.setAmount(tx.getAmount());
        dto.setCurrency(tx.getCurrency());
        dto.setPaymentGateway(tx.getProvider());
        dto.setGatewayOrderId(tx.getProviderTransactionId());
        dto.setGatewayPaymentId(tx.getProviderTransactionId());
        dto.setStatus(tx.getStatus() != null ? tx.getStatus().name() : null);
        dto.setPaymentMethod(tx.getPaymentMethodType() != null ? tx.getPaymentMethodType().name() : null);
        dto.setCreatedAt(tx.getCreatedAt());
        dto.setUpdatedAt(tx.getUpdatedAt());
        return dto;
    }

    private static String nullSafe(String v) {
        return v != null ? v : "";
    }
}
