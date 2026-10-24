package com.railconnect.payment_service.provider;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.payment_service.config.PaymentProviderProperties;
import com.railconnect.payment_service.domain.PaymentMethodType;
import com.railconnect.payment_service.domain.PaymentProviderType;
import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.domain.money.MoneyUtils;
import com.railconnect.payment_service.exception.ProviderConfigurationException;
import com.railconnect.payment_service.exception.ProviderException;
import com.railconnect.payment_service.exception.ProviderOutcomeUnknownException;
import com.railconnect.payment_service.exception.ProviderRequestFailedException;
import com.razorpay.Order;
import com.razorpay.Payment;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Refund;
import com.razorpay.Utils;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/**
 * Production Razorpay adapter.
 *
 * <p>Implements the real Razorpay Orders API flow:
 * <ol>
 *   <li>{@code POST /v1/orders} — creates an order. In {@code MANUAL} capture mode the order is
 *       created with {@code payment_capture=0}, so funds are only authorized at checkout.</li>
 *   <li>The client opens Razorpay Checkout with the returned {@code order_id} and the public key id.</li>
 *   <li>The backend verifies the checkout signature
 *       ({@code HMAC-SHA256(order_id|payment_id, key_secret)}) and then calls
 *       {@code POST /v1/payments/:id/capture} to settle the funds.</li>
 * </ol>
 *
 * <p>Razorpay-native types never escape this class.
 */
@Component
public class RazorpayPaymentProvider implements PaymentProvider {

    private static final Logger log = LoggerFactory.getLogger(RazorpayPaymentProvider.class);

    private static final String PROVIDER = "RAZORPAY";
    private static final String CURRENCY_INR = "INR";

    private final PaymentProviderProperties properties;
    private final ProviderLogService providerLogService;
    private final ObjectMapper objectMapper;
    private final ProviderCapabilities capabilities;

    public RazorpayPaymentProvider(PaymentProviderProperties properties,
                                   ProviderLogService providerLogService,
                                   ObjectMapper objectMapper) {
        this.properties = properties;
        this.providerLogService = providerLogService;
        this.objectMapper = objectMapper;
        this.capabilities = new ProviderCapabilities(
                PaymentProviderType.RAZORPAY,
                Set.of(PaymentMethodType.UPI, PaymentMethodType.NET_BANKING, PaymentMethodType.CARD,
                        PaymentMethodType.WALLET, PaymentMethodType.OTHER),
                Set.of(CURRENCY_INR),
                true,
                true,
                true
        );
    }

    @Override
    public PaymentProviderType getProviderType() {
        return PaymentProviderType.RAZORPAY;
    }

    @Override
    public ProviderCapabilities getCapabilities() {
        return capabilities;
    }

    /**
     * Builds a client bound to the configured credentials.
     *
     * @throws ProviderConfigurationException when credentials are absent or still placeholders, so
     *         an unconfigured provider can never produce a usable order.
     */
    private RazorpayClient getClient() throws RazorpayException {
        PaymentProviderProperties.RazorpayConfig cfg = properties.getRazorpay();
        if (cfg == null || !cfg.isConfigured()) {
            throw new ProviderConfigurationException(PROVIDER,
                    "Razorpay credentials are not configured (set RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET)");
        }
        return new RazorpayClient(cfg.getKeyId(), cfg.getKeySecret());
    }

    // ─── Initiation ───────────────────────────────────────────────────────────

    @Override
    @CircuitBreaker(name = "razorpay")
    @Retry(name = "provider-retry")
    public NormalizedPaymentResult initiatePayment(NormalizedPaymentRequest request) {
        long start = System.currentTimeMillis();
        Map<String, Object> reqMap = new LinkedHashMap<>();
        try {
            PaymentProviderProperties.RazorpayConfig cfg = properties.getRazorpay();
            if (cfg == null || !cfg.isConfigured()) {
                throw new ProviderConfigurationException(PROVIDER,
                        "Razorpay credentials are not configured (set RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET)");
            }

            long amountMinor = MoneyUtils.toMinorUnits(request.getAmount(), request.getCurrency());
            reqMap.put("amount", amountMinor);
            reqMap.put("currency", request.getCurrency());
            reqMap.put("receipt", request.getTransactionId());
            // MANUAL capture: funds are authorized at checkout and captured by this backend after
            // signature verification. AUTO capture: Razorpay settles immediately.
            reqMap.put("payment_capture", cfg.isAutoCapture() ? 1 : 0);

            JSONObject notes = new JSONObject();
            notes.put("transactionId", request.getTransactionId());
            notes.put("bookingId", nullSafe(request.getBookingId()));
            notes.put("pnr", nullSafe(request.getPnr()));
            reqMap.put("notes", notes);

            RazorpayClient client = getClient();
            Order order = client.orders.create(new JSONObject(reqMap));

            long latency = System.currentTimeMillis() - start;
            Map<String, Object> respMap = toMap(order.toString());
            providerLogService.logCall(PROVIDER, "/orders", "POST", 200, reqMap, respMap, latency,
                    true, null, request.getTransactionId(), null);

            String orderId = order.get("id");
            return new NormalizedPaymentResult(orderId, orderId, request.getAmount(),
                    request.getCurrency(), PaymentStatus.PENDING.name());
        } catch (ProviderConfigurationException e) {
            throw e;
        } catch (RazorpayException e) {
            long latency = System.currentTimeMillis() - start;
            if (isTimeout(e)) {
                providerLogService.logCall(PROVIDER, "/orders", "POST", 504, reqMap, null, latency,
                        false, e.getMessage(), request.getTransactionId(), null);
                throw new ProviderOutcomeUnknownException(PROVIDER,
                        "POST /orders timed out: " + e.getMessage(), e);
            }
            providerLogService.logCall(PROVIDER, "/orders", "POST", 502, reqMap, null, latency,
                    false, e.getMessage(), request.getTransactionId(), null);
            throw new ProviderRequestFailedException(PROVIDER, describe(e));
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            providerLogService.logCall(PROVIDER, "/orders", "POST", 500, reqMap, null, latency,
                    false, e.getMessage(), request.getTransactionId(), null);
            throw new ProviderException(PROVIDER, "Failed to initiate payment: " + e.getMessage(), e);
        }
    }

    // ─── Capture ──────────────────────────────────────────────────────────────

    @Override
    @CircuitBreaker(name = "razorpay")
    @Retry(name = "provider-retry")
    public NormalizedCaptureResult capturePayment(NormalizedCaptureRequest request) {
        long start = System.currentTimeMillis();
        String paymentId = request.getProviderTransactionId();
        String path = "/payments/" + paymentId + "/capture";
        Map<String, Object> reqMap = new LinkedHashMap<>();
        try {
            long amountMinor = MoneyUtils.toMinorUnits(request.getAmount(), request.getCurrency());
            reqMap.put("amount", amountMinor);
            reqMap.put("currency", request.getCurrency());

            RazorpayClient client = getClient();
            Payment payment = client.payments.capture(paymentId, new JSONObject(reqMap));

            long latency = System.currentTimeMillis() - start;
            Map<String, Object> respMap = toMap(payment.toString());
            providerLogService.logCall(PROVIDER, path, "POST", 200, reqMap, respMap, latency,
                    true, null, null, null);

            String status = payment.has("status") ? payment.get("status").toString() : "captured";
            return new NormalizedCaptureResult(payment.get("id"), request.getAmount(),
                    request.getCurrency(), mapPaymentStatus(status));
        } catch (ProviderConfigurationException e) {
            throw e;
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            if (isTimeout(e)) {
                providerLogService.logCall(PROVIDER, path, "POST", 504, reqMap, null, latency,
                        false, e.getMessage(), null, null);
                throw new ProviderOutcomeUnknownException(PROVIDER,
                        "Payment capture timed out: " + e.getMessage(), e);
            }
            providerLogService.logCall(PROVIDER, path, "POST", 502, reqMap, null, latency,
                    false, e.getMessage(), null, null);
            throw new ProviderRequestFailedException(PROVIDER, "Capture failed: " + describe(e));
        }
    }

    // ─── Refunds ──────────────────────────────────────────────────────────────

    @Override
    @CircuitBreaker(name = "razorpay")
    @Retry(name = "provider-retry")
    public NormalizedRefundResult refundPayment(NormalizedRefundRequest request) {
        long start = System.currentTimeMillis();
        String paymentId = request.getProviderTransactionId();
        String path = "/payments/" + paymentId + "/refund";
        Map<String, Object> reqMap = new LinkedHashMap<>();
        try {
            long amountMinor = MoneyUtils.toMinorUnits(request.getAmount(), request.getCurrency());
            reqMap.put("amount", amountMinor);
            // An explicit amount means partial refunds are allowed; never reverse_all here.
            reqMap.put("reverse_all", 0);
            reqMap.put("speed", "normal");

            JSONObject notes = new JSONObject();
            notes.put("transactionId", nullSafe(request.getTransactionId()));
            notes.put("refundId", nullSafe(request.getRefundId()));
            notes.put("reason", request.getReason() != null ? request.getReason() : "User Requested");
            reqMap.put("notes", notes);

            RazorpayClient client = getClient();
            Refund refund = client.payments.refund(paymentId, new JSONObject(reqMap));

            long latency = System.currentTimeMillis() - start;
            Map<String, Object> respMap = toMap(refund.toString());
            providerLogService.logCall(PROVIDER, path, "POST", 200, reqMap, respMap, latency,
                    true, null, request.getTransactionId(), request.getRefundId());

            String refundId = refund.get("id");
            String statusStr = refund.has("status") ? refund.get("status").toString() : "processed";
            return new NormalizedRefundResult(refundId, mapRefundStatus(statusStr),
                    request.getAmount(), request.getCurrency(), respMap);
        } catch (ProviderConfigurationException e) {
            throw e;
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            if (isTimeout(e)) {
                providerLogService.logCall(PROVIDER, path, "POST", 504, reqMap, null, latency,
                        false, e.getMessage(), request.getTransactionId(), request.getRefundId());
                throw new ProviderOutcomeUnknownException(PROVIDER,
                        "Refund call timed out: " + e.getMessage(), e);
            }
            providerLogService.logCall(PROVIDER, path, "POST", 502, reqMap, null, latency,
                    false, e.getMessage(), request.getTransactionId(), request.getRefundId());
            throw new ProviderRequestFailedException(PROVIDER, "Refund failed: " + describe(e));
        }
    }

    // ─── Status lookups ───────────────────────────────────────────────────────

    /**
     * Fetches authoritative status.
     *
     * <p>When the given id is an {@code order_*} the order is fetched and, if it carries a payment,
     * that payment is fetched too so the returned status reflects capture rather than the weaker
     * order-level {@code paid} flag.
     */
    @Override
    public NormalizedTransactionStatus getTransactionStatus(String providerTransactionId) {
        long start = System.currentTimeMillis();
        try {
            RazorpayClient client = getClient();

            if (providerTransactionId.startsWith("order_")) {
                Order order = client.orders.fetch(providerTransactionId);
                Map<String, Object> orderMap = toMap(order.toString());
                long latency = System.currentTimeMillis() - start;
                providerLogService.logCall(PROVIDER, "/orders/" + providerTransactionId, "GET", 200,
                        null, orderMap, latency, true, null, null, null);

                String orderStatus = String.valueOf(orderMap.getOrDefault("status", "created"));
                BigDecimal amount = minorToAmount(orderMap.get("amount"), orderMap.get("currency"));

                // Resolve the underlying payment for a precise capture status.
                String paymentId = firstPaymentId(orderMap);
                if (paymentId != null) {
                    try {
                        Payment payment = client.payments.fetch(paymentId);
                        Map<String, Object> payMap = toMap(payment.toString());
                        String payStatus = String.valueOf(payMap.getOrDefault("status", orderStatus));
                        BigDecimal captured = "captured".equalsIgnoreCase(payStatus)
                                ? minorToAmount(payMap.get("amount"), payMap.get("currency"))
                                : BigDecimal.ZERO;
                        BigDecimal refunded = minorToAmount(payMap.get("amount_refunded"), payMap.get("currency"));
                        return new NormalizedTransactionStatus(paymentId, mapPaymentStatus(payStatus),
                                captured, refunded,
                                String.valueOf(payMap.getOrDefault("currency", CURRENCY_INR)),
                                Instant.now(), payStatus);
                    } catch (Exception payEx) {
                        log.debug("Could not fetch payment {} for order {}: {}",
                                paymentId, providerTransactionId, payEx.getMessage());
                    }
                }

                return new NormalizedTransactionStatus(providerTransactionId,
                        mapOrderStatus(orderStatus), amount, BigDecimal.ZERO,
                        String.valueOf(orderMap.getOrDefault("currency", CURRENCY_INR)),
                        Instant.now(), orderStatus);
            }

            Payment payment = client.payments.fetch(providerTransactionId);
            Map<String, Object> payMap = toMap(payment.toString());
            long latency = System.currentTimeMillis() - start;
            providerLogService.logCall(PROVIDER, "/payments/" + providerTransactionId, "GET", 200,
                    null, payMap, latency, true, null, null, null);

            String status = String.valueOf(payMap.getOrDefault("status", "created"));
            BigDecimal captured = "captured".equalsIgnoreCase(status)
                    ? minorToAmount(payMap.get("amount"), payMap.get("currency"))
                    : BigDecimal.ZERO;
            BigDecimal refunded = minorToAmount(payMap.get("amount_refunded"), payMap.get("currency"));
            return new NormalizedTransactionStatus(providerTransactionId, mapPaymentStatus(status),
                    captured, refunded,
                    String.valueOf(payMap.getOrDefault("currency", CURRENCY_INR)),
                    Instant.now(), status);
        } catch (ProviderConfigurationException e) {
            throw e;
        } catch (Exception e) {
            throw new ProviderRequestFailedException(PROVIDER,
                    "Failed to fetch transaction status: " + describe(e));
        }
    }

    @Override
    public NormalizedRefundStatus getRefundStatus(String providerRefundId) {
        try {
            RazorpayClient client = getClient();
            Refund refund = client.refunds.fetch(providerRefundId);
            Map<String, Object> map = toMap(refund.toString());
            String status = String.valueOf(map.getOrDefault("status", "processed"));
            BigDecimal amount = minorToAmount(map.get("amount"), map.get("currency"));
            return new NormalizedRefundStatus(providerRefundId, mapRefundStatus(status), amount,
                    String.valueOf(map.getOrDefault("currency", CURRENCY_INR)), status, Instant.now());
        } catch (ProviderConfigurationException e) {
            throw e;
        } catch (Exception e) {
            throw new ProviderRequestFailedException(PROVIDER,
                    "Failed to fetch refund status: " + describe(e));
        }
    }

    // ─── Signature verification ───────────────────────────────────────────────

    /**
     * Verifies the checkout signature returned by Razorpay Checkout.
     *
     * <p>Computed as {@code HMAC_SHA256(order_id + "|" + payment_id, key_secret)}. There is no
     * test-mode bypass: an invalid or missing signature is a failure.
     *
     * @return true only when the signature is cryptographically valid.
     */
    public boolean verifyPaymentSignature(String orderId, String paymentId, String signature) {
        PaymentProviderProperties.RazorpayConfig cfg = properties.getRazorpay();
        if (cfg == null || !cfg.isConfigured()) {
            log.error("Cannot verify Razorpay payment signature: provider is not configured");
            return false;
        }
        if (isBlank(orderId) || isBlank(paymentId) || isBlank(signature)) {
            log.warn("Razorpay payment signature verification rejected: missing order/payment/signature");
            return false;
        }
        try {
            JSONObject attributes = new JSONObject();
            attributes.put("razorpay_order_id", orderId);
            attributes.put("razorpay_payment_id", paymentId);
            attributes.put("razorpay_signature", signature);
            return Utils.verifyPaymentSignature(attributes, cfg.getKeySecret());
        } catch (RazorpayException e) {
            log.warn("Razorpay payment signature verification failed: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public boolean verifyWebhookSignature(byte[] payload, Map<String, String> headers) {
        PaymentProviderProperties.RazorpayConfig cfg = properties.getRazorpay();
        if (cfg == null || !cfg.isWebhookConfigured()) {
            log.error("Cannot verify Razorpay webhook: RAZORPAY_WEBHOOK_SECRET is not configured");
            return false;
        }
        String signature = header(headers, "x-razorpay-signature");
        if (isBlank(signature) || payload == null || payload.length == 0) {
            return false;
        }
        try {
            return Utils.verifyWebhookSignature(new String(payload, StandardCharsets.UTF_8),
                    signature, cfg.getWebhookSecret());
        } catch (RazorpayException e) {
            log.warn("Razorpay webhook signature verification failed: {}", e.getMessage());
            return false;
        }
    }

    // ─── Webhook parsing ──────────────────────────────────────────────────────

    @Override
    public NormalizedWebhookEvent parseWebhookEvent(byte[] payload, Map<String, String> headers) {
        try {
            String payloadString = new String(payload, StandardCharsets.UTF_8);
            JSONObject json = new JSONObject(payloadString);

            String eventType = json.optString("event");
            JSONObject payloadObj = json.optJSONObject("payload");
            if (payloadObj == null) {
                throw new ProviderRequestFailedException(PROVIDER, "Webhook payload missing 'payload' object");
            }

            String providerTransactionId = null;
            String providerRefundId = null;
            BigDecimal amount = null;
            String currency = CURRENCY_INR;
            String paymentMethodRaw = null;
            String failureReason = null;
            PaymentStatus paymentStatus = null;
            RefundStatus refundStatus = null;

            JSONObject paymentEntity = entityOf(payloadObj, "payment");
            if (paymentEntity != null) {
                providerTransactionId = paymentEntity.optString("id", null);
                currency = paymentEntity.optString("currency", CURRENCY_INR);
                amount = minorToAmount(paymentEntity.opt("amount"), currency);
                paymentMethodRaw = paymentEntity.optString("method", null);
                JSONObject errorDescription = paymentEntity.optJSONObject("error_description");
                if (errorDescription != null) {
                    failureReason = errorDescription.optString("description", null);
                }
            }

            JSONObject refundEntity = entityOf(payloadObj, "refund");
            if (refundEntity != null) {
                providerRefundId = refundEntity.optString("id", null);
                if (providerTransactionId == null) {
                    providerTransactionId = refundEntity.optString("payment_id", null);
                }
                currency = refundEntity.optString("currency", currency);
                amount = minorToAmount(refundEntity.opt("amount"), currency);
            }

            // Razorpay does not guarantee a unique event id on every delivery; derive a stable key
            // from the account, event name and the entity it concerns so redeliveries dedupe.
            String entityId = providerRefundId != null ? providerRefundId : providerTransactionId;
            String providerEventId = json.optString("account_id", "rzp") + ":" + eventType + ":"
                    + (entityId != null ? entityId : json.optLong("created_at", System.currentTimeMillis()));

            switch (eventType == null ? "" : eventType) {
                case "payment.authorized" -> paymentStatus = PaymentStatus.AUTHORIZED;
                case "payment.captured" -> paymentStatus = PaymentStatus.CAPTURED;
                case "payment.failed" -> paymentStatus = PaymentStatus.FAILED;
                case "refund.created" -> refundStatus = RefundStatus.REFUND_PROCESSING;
                case "refund.processed" -> {
                    refundStatus = RefundStatus.REFUND_COMPLETED;
                    paymentStatus = PaymentStatus.REFUNDED;
                }
                case "refund.failed" -> refundStatus = RefundStatus.REFUND_FAILED;
                case "refund.speed_changed" -> refundStatus = RefundStatus.REFUND_PROCESSING;
                default -> log.info("Unhandled Razorpay webhook event type: {}", eventType);
            }

            return new NormalizedWebhookEvent(eventType, providerEventId, providerTransactionId,
                    providerRefundId, amount, currency, paymentStatus, refundStatus,
                    toMap(payloadString), Instant.now(), paymentMethodRaw, failureReason);
        } catch (ProviderRequestFailedException e) {
            throw e;
        } catch (Exception e) {
            throw new ProviderRequestFailedException(PROVIDER,
                    "Failed to parse webhook event: " + e.getMessage());
        }
    }

    // ─── Mapping helpers ──────────────────────────────────────────────────────

    /** Maps a Razorpay payment status to the canonical platform status. */
    private PaymentStatus mapPaymentStatus(String status) {
        if (status == null) {
            return PaymentStatus.PENDING;
        }
        return switch (status.toLowerCase(Locale.ROOT)) {
            case "captured" -> PaymentStatus.CAPTURED;
            case "authorized" -> PaymentStatus.AUTHORIZED;
            case "failed" -> PaymentStatus.FAILED;
            case "refunded" -> PaymentStatus.REFUNDED;
            default -> PaymentStatus.PENDING;
        };
    }

    /** Maps an order-level status when no payment entity is available. */
    private PaymentStatus mapOrderStatus(String status) {
        if (status == null) {
            return PaymentStatus.PENDING;
        }
        return switch (status.toLowerCase(Locale.ROOT)) {
            // Order "paid" only means a payment succeeded; it is not proof of capture.
            case "paid" -> PaymentStatus.AUTHORIZED;
            default -> PaymentStatus.PENDING;
        };
    }

    private RefundStatus mapRefundStatus(String status) {
        if (status == null) {
            return RefundStatus.REFUND_PROCESSING;
        }
        return switch (status.toLowerCase(Locale.ROOT)) {
            case "processed" -> RefundStatus.REFUND_COMPLETED;
            case "failed" -> RefundStatus.REFUND_FAILED;
            default -> RefundStatus.REFUND_PROCESSING;
        };
    }

    private PaymentMethodType mapMethod(String method) {
        if (method == null) {
            return PaymentMethodType.OTHER;
        }
        return switch (method.toLowerCase(Locale.ROOT)) {
            case "upi" -> PaymentMethodType.UPI;
            case "netbanking" -> PaymentMethodType.NET_BANKING;
            case "card" -> PaymentMethodType.CARD;
            case "wallet" -> PaymentMethodType.WALLET;
            default -> PaymentMethodType.OTHER;
        };
    }

    private String firstPaymentId(Map<String, Object> orderMap) {
        Object value = orderMap.get("payments");
        if (value instanceof Map<?, ?> payments && !payments.isEmpty()) {
            // Razorpay returns { "<payment_id>": { ... } }; prefer a captured entry.
            String fallback = null;
            for (Map.Entry<?, ?> entry : payments.entrySet()) {
                String key = String.valueOf(entry.getKey());
                if (fallback == null) {
                    fallback = key;
                }
                if (entry.getValue() instanceof Map<?, ?> details) {
                    Object st = details.get("status");
                    if (st != null && "captured".equalsIgnoreCase(String.valueOf(st))) {
                        return key;
                    }
                }
            }
            return fallback;
        }
        return null;
    }

    private JSONObject entityOf(JSONObject payloadObj, String key) {
        JSONObject wrapper = payloadObj.optJSONObject(key);
        return wrapper != null ? wrapper.optJSONObject("entity") : null;
    }

    private BigDecimal minorToAmount(Object minor, Object currency) {
        if (minor == null) {
            return BigDecimal.ZERO;
        }
        try {
            long value = minor instanceof Number n ? n.longValue() : Long.parseLong(String.valueOf(minor));
            return MoneyUtils.fromMinorUnits(value, currency != null ? String.valueOf(currency) : CURRENCY_INR);
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private Map<String, Object> toMap(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }

    private String header(Map<String, String> headers, String name) {
        if (headers == null) {
            return null;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private boolean isTimeout(Exception e) {
        if (e instanceof SocketTimeoutException || e.getCause() instanceof SocketTimeoutException) {
            return true;
        }
        String msg = e.getMessage();
        return msg != null && msg.toLowerCase(Locale.ROOT).contains("timeout");
    }

    private String describe(Exception e) {
        String msg = e.getMessage();
        return msg != null ? msg : e.getClass().getSimpleName();
    }

    private static String nullSafe(String v) {
        return v != null ? v : "";
    }

    private static boolean isBlank(String v) {
        return v == null || v.isBlank();
    }
}
