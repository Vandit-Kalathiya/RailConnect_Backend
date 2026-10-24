package com.railconnect.payment_service.provider;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.payment_service.config.PaymentProviderProperties;
import com.railconnect.payment_service.domain.PaymentMethodType;
import com.railconnect.payment_service.domain.PaymentProviderType;
import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.exception.ProviderConfigurationException;
import com.railconnect.payment_service.exception.ProviderException;
import com.railconnect.payment_service.exception.ProviderOutcomeUnknownException;
import com.railconnect.payment_service.exception.ProviderRequestFailedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Production Cashfree Payments (PG v3) adapter.
 *
 * <p>Flow implemented:
 * <ol>
 *   <li>{@code POST /pg/orders} — creates an order and returns {@code payment_session_id}.</li>
 *   <li>The client opens Cashfree Checkout with that session id. Cashfree collects the instrument
 *       details itself, so no card/UPI data ever touches RailConnect.</li>
 *   <li>Cashfree has <em>no</em> client-side payment signature. Authoritative confirmation comes
 *       from {@code GET /pg/orders/{order_id}} (used by the backend verify endpoint) and is
 *       reconciled by the {@code PAYMENT_SUCCESS_WEBHOOK}.</li>
 * </ol>
 *
 * <p>Webhook signatures are {@code Base64(HMAC-SHA256(timestamp + rawBody, clientSecret))},
 * compared in constant time. Cashfree-native types never escape this class.
 */
@Component("cashfreePaymentProvider")
public class CashfreePaymentProvider implements PaymentProvider {

    private static final Logger log = LoggerFactory.getLogger(CashfreePaymentProvider.class);

    private static final String PROVIDER = "CASHFREE";
    private static final String CURRENCY_INR = "INR";

    /**
     * Placeholder contact used when the caller supplies no phone number. Cashfree rejects an order
     * whose {@code customer_details.customer_phone} is missing, so a valid-format value must always
     * be sent. This is a routing detail only and is never presented to the customer.
     */
    private static final String DEFAULT_CUSTOMER_PHONE = "9999999999";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);

    private final PaymentProviderProperties properties;
    private final ProviderLogService providerLogService;
    private final ObjectMapper objectMapper;
    private final ProviderCapabilities capabilities;
    private final HttpClient httpClient;

    public CashfreePaymentProvider(PaymentProviderProperties properties,
                                   ProviderLogService providerLogService,
                                   ObjectMapper objectMapper) {
        this.properties = properties;
        this.providerLogService = providerLogService;
        this.objectMapper = objectMapper;
        this.capabilities = new ProviderCapabilities(
                PaymentProviderType.CASHFREE,
                Set.of(PaymentMethodType.CARD, PaymentMethodType.UPI, PaymentMethodType.NET_BANKING,
                        PaymentMethodType.NETBANKING, PaymentMethodType.WALLET, PaymentMethodType.OTHER),
                Set.of(CURRENCY_INR),
                true,
                true,
                true
        );
        this.httpClient = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
    }

    @Override
    public PaymentProviderType getProviderType() {
        return PaymentProviderType.CASHFREE;
    }

    @Override
    public ProviderCapabilities getCapabilities() {
        return capabilities;
    }

    private PaymentProviderProperties.CashfreeConfig requireConfig() {
        PaymentProviderProperties.CashfreeConfig cfg = properties.getCashfree();
        if (cfg == null || !cfg.isConfigured()) {
            throw new ProviderConfigurationException(PROVIDER,
                    "Cashfree credentials are not configured (set CASHFREE_APP_ID and CASHFREE_SECRET_KEY)");
        }
        return cfg;
    }

    // ─── Initiation ───────────────────────────────────────────────────────────

    @Override
    @CircuitBreaker(name = "cashfree")
    @Retry(name = "provider-retry")
    public NormalizedPaymentResult initiatePayment(NormalizedPaymentRequest request) {
        long start = System.currentTimeMillis();
        String orderId = request.getTransactionId();
        Map<String, Object> reqMap = new LinkedHashMap<>();

        try {
            PaymentProviderProperties.CashfreeConfig cfg = requireConfig();

            if (!CURRENCY_INR.equalsIgnoreCase(request.getCurrency())) {
                throw new ProviderRequestFailedException(PROVIDER,
                        "Cashfree supports INR only. Received: " + request.getCurrency());
            }

            // Cashfree order_id must be <= 50 chars, alphanumeric plus _ and -.
            reqMap.put("order_id", sanitizeOrderId(orderId));
            // Cashfree expects a major-unit decimal, not minor units.
            reqMap.put("order_amount", request.getAmount().setScale(2, RoundingMode.HALF_UP));
            reqMap.put("order_currency", CURRENCY_INR);

            // Cashfree rejects order creation outright when customer_phone or customer_email is
            // absent, so both are filled with a syntactically valid fallback rather than omitted.
            Map<String, Object> customerDetails = new LinkedHashMap<>();
            customerDetails.put("customer_id", customerId(request, orderId));
            customerDetails.put("customer_phone", normalizePhone(request.getCustomerPhone()));
            customerDetails.put("customer_email", normalizeEmail(request.getCustomerEmail(), orderId));
            if (notBlank(request.getCustomerName())) {
                customerDetails.put("customer_name", request.getCustomerName().trim());
            }
            reqMap.put("customer_details", customerDetails);

            Map<String, Object> orderMeta = new LinkedHashMap<>();
            String returnUrl = buildReturnUrl(cfg, orderId);
            if (notBlank(returnUrl)) {
                orderMeta.put("return_url", returnUrl);
            }
            if (notBlank(request.getNotifyUrl())) {
                orderMeta.put("notify_url", request.getNotifyUrl());
            }
            if (!orderMeta.isEmpty()) {
                reqMap.put("order_meta", orderMeta);
            }

            Map<String, Object> tags = new LinkedHashMap<>();
            tags.put("transactionId", orderId);
            tags.put("bookingId", nullSafe(request.getBookingId()));
            tags.put("pnr", nullSafe(request.getPnr()));
            reqMap.put("order_tags", tags);

            HttpResponse<String> response = send(cfg, "/orders", "POST",
                    objectMapper.writeValueAsString(reqMap), request.getIdempotencyKey());
            long latency = System.currentTimeMillis() - start;

            if (isSuccess(response.statusCode())) {
                Map<String, Object> respMap = readMap(response.body());
                providerLogService.logCall(PROVIDER, "/pg/orders", "POST", response.statusCode(),
                        reqMap, respMap, latency, true, null, orderId, null);

                String paymentSessionId = asString(respMap.get("payment_session_id"));
                if (!notBlank(paymentSessionId)) {
                    throw new ProviderRequestFailedException(PROVIDER,
                            "Cashfree did not return a payment_session_id for order " + orderId);
                }
                // providerTransactionId stays the Cashfree order_id because refunds and status
                // lookups are keyed by order_id in the PG v3 API.
                return new NormalizedPaymentResult(
                        asString(respMap.getOrDefault("order_id", orderId)),
                        paymentSessionId,
                        request.getAmount(),
                        CURRENCY_INR,
                        PaymentStatus.PENDING.name());
            }

            providerLogService.logCall(PROVIDER, "/pg/orders", "POST", response.statusCode(),
                    reqMap, null, latency, false, response.body(), orderId, null);
            throw new ProviderRequestFailedException(PROVIDER,
                    "Cashfree order creation failed (" + response.statusCode() + "): "
                            + extractProviderMessage(response.body()));
        } catch (HttpTimeoutException | SocketTimeoutException e) {
            long latency = System.currentTimeMillis() - start;
            providerLogService.logCall(PROVIDER, "/pg/orders", "POST", 504, reqMap, null, latency,
                    false, e.getMessage(), orderId, null);
            throw new ProviderOutcomeUnknownException(PROVIDER,
                    "Order creation timed out: " + e.getMessage(), e);
        } catch (ProviderConfigurationException | ProviderRequestFailedException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProviderException(PROVIDER, "Order creation interrupted", e);
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            providerLogService.logCall(PROVIDER, "/pg/orders", "POST", 500, reqMap, null, latency,
                    false, e.getMessage(), orderId, null);
            throw new ProviderException(PROVIDER, "Failed to initiate payment with Cashfree: "
                    + e.getMessage(), e);
        }
    }

    // ─── Capture ──────────────────────────────────────────────────────────────

    /**
     * Cashfree captures automatically when the customer completes payment; there is no separate
     * capture API. This reads the order back so callers never receive a fabricated success.
     */
    @Override
    public NormalizedCaptureResult capturePayment(NormalizedCaptureRequest request) {
        NormalizedTransactionStatus status = getTransactionStatus(request.getProviderTransactionId());
        return new NormalizedCaptureResult(
                request.getProviderTransactionId(),
                status.getCapturedAmount() != null ? status.getCapturedAmount() : BigDecimal.ZERO,
                request.getCurrency(),
                status.getStatus());
    }

    // ─── Refunds ──────────────────────────────────────────────────────────────

    @Override
    @CircuitBreaker(name = "cashfree")
    @Retry(name = "provider-retry")
    public NormalizedRefundResult refundPayment(NormalizedRefundRequest request) {
        long start = System.currentTimeMillis();
        String orderId = request.getProviderTransactionId();
        String refundId = request.getRefundId();
        String path = "/pg/orders/" + orderId + "/refunds";
        Map<String, Object> reqMap = new LinkedHashMap<>();

        try {
            PaymentProviderProperties.CashfreeConfig cfg = requireConfig();

            reqMap.put("refund_id", sanitizeOrderId(refundId));
            reqMap.put("refund_amount", request.getAmount().setScale(2, RoundingMode.HALF_UP));
            if (notBlank(request.getReason())) {
                reqMap.put("refund_note", request.getReason());
            }
            // "normal" is the standard speed; "instant" is opt-in per merchant.
            reqMap.put("refund_speed", "normal");

            HttpResponse<String> response = send(cfg, "/orders/" + orderId + "/refunds", "POST",
                    objectMapper.writeValueAsString(reqMap), request.getIdempotencyKey());
            long latency = System.currentTimeMillis() - start;

            if (isSuccess(response.statusCode())) {
                Map<String, Object> respMap = readMap(response.body());
                providerLogService.logCall(PROVIDER, path, "POST", response.statusCode(),
                        reqMap, respMap, latency, true, null, request.getTransactionId(), refundId);

                String cfRefundId = asString(respMap.get("cf_refund_id"));
                String refundStatus = asString(respMap.get("refund_status"));
                return new NormalizedRefundResult(
                        notBlank(cfRefundId) ? cfRefundId : refundId,
                        mapRefundStatus(refundStatus),
                        request.getAmount(),
                        CURRENCY_INR,
                        respMap);
            }

            providerLogService.logCall(PROVIDER, path, "POST", response.statusCode(),
                    reqMap, null, latency, false, response.body(), request.getTransactionId(), refundId);
            throw new ProviderRequestFailedException(PROVIDER,
                    "Cashfree refund failed (" + response.statusCode() + "): "
                            + extractProviderMessage(response.body()));
        } catch (HttpTimeoutException | SocketTimeoutException e) {
            long latency = System.currentTimeMillis() - start;
            providerLogService.logCall(PROVIDER, path, "POST", 504, reqMap, null, latency,
                    false, e.getMessage(), request.getTransactionId(), refundId);
            throw new ProviderOutcomeUnknownException(PROVIDER,
                    "Refund request timed out: " + e.getMessage(), e);
        } catch (ProviderConfigurationException | ProviderRequestFailedException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProviderException(PROVIDER, "Refund request interrupted", e);
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            providerLogService.logCall(PROVIDER, path, "POST", 500, reqMap, null, latency,
                    false, e.getMessage(), request.getTransactionId(), refundId);
            throw new ProviderException(PROVIDER, "Refund execution failed: " + e.getMessage(), e);
        }
    }

    // ─── Status lookups ───────────────────────────────────────────────────────

    /**
     * Authoritative order status from Cashfree. This is what makes server-side confirmation
     * possible without a publicly reachable webhook URL.
     */
    @Override
    public NormalizedTransactionStatus getTransactionStatus(String providerTransactionId) {
        long start = System.currentTimeMillis();
        String path = "/pg/orders/" + providerTransactionId;
        try {
            PaymentProviderProperties.CashfreeConfig cfg = requireConfig();

            HttpResponse<String> response = send(cfg, "/orders/" + providerTransactionId, "GET", null, null);
            long latency = System.currentTimeMillis() - start;

            if (response.statusCode() == 200) {
                Map<String, Object> respMap = readMap(response.body());
                providerLogService.logCall(PROVIDER, path, "GET", 200, null, respMap, latency,
                        true, null, null, null);

                String orderStatus = asString(respMap.get("order_status"));
                BigDecimal orderAmount = asDecimal(respMap.get("order_amount"));
                PaymentStatus mapped = mapOrderStatus(orderStatus);

                // order_amount is the order total; only a PAID order represents captured funds.
                BigDecimal captured = mapped == PaymentStatus.CAPTURED ? orderAmount : BigDecimal.ZERO;
                BigDecimal refunded = asDecimal(respMap.get("order_amount_refunded"));

                return new NormalizedTransactionStatus(providerTransactionId, mapped, captured,
                        refunded, CURRENCY_INR, Instant.now(), orderStatus);
            }

            if (response.statusCode() == 404) {
                providerLogService.logCall(PROVIDER, path, "GET", 404, null, null, latency,
                        false, "Order not found", null, null);
                throw new ProviderRequestFailedException(PROVIDER,
                        "Cashfree order not found: " + providerTransactionId);
            }

            providerLogService.logCall(PROVIDER, path, "GET", response.statusCode(), null, null, latency,
                    false, response.body(), null, null);
            throw new ProviderRequestFailedException(PROVIDER,
                    "Order lookup failed (" + response.statusCode() + "): "
                            + extractProviderMessage(response.body()));
        } catch (ProviderConfigurationException | ProviderRequestFailedException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProviderRequestFailedException(PROVIDER, "Order lookup interrupted");
        } catch (Exception e) {
            throw new ProviderRequestFailedException(PROVIDER,
                    "Failed to retrieve transaction status: " + e.getMessage());
        }
    }

    /**
     * Refund status when only the refund id is known.
     *
     * <p>The PG v3 API requires the parent order id in the path, so without it the refund is
     * reported as still processing rather than falsely completed. Use
     * {@link #getRefundStatus(String, String)} when the order id is available.
     */
    @Override
    public NormalizedRefundStatus getRefundStatus(String providerRefundId) {
        return new NormalizedRefundStatus(providerRefundId, RefundStatus.REFUND_PROCESSING,
                BigDecimal.ZERO, CURRENCY_INR, "PENDING", Instant.now());
    }

    /**
     * Refund status resolved against its parent order — the accurate form for Cashfree.
     */
    public NormalizedRefundStatus getRefundStatus(String orderId, String providerRefundId) {
        long start = System.currentTimeMillis();
        String path = "/pg/orders/" + orderId + "/refunds/" + providerRefundId;
        try {
            PaymentProviderProperties.CashfreeConfig cfg = requireConfig();

            HttpResponse<String> response = send(cfg,
                    "/orders/" + orderId + "/refunds/" + providerRefundId, "GET", null, null);
            long latency = System.currentTimeMillis() - start;

            if (response.statusCode() == 200) {
                Map<String, Object> respMap = readMap(response.body());
                providerLogService.logCall(PROVIDER, path, "GET", 200, null, respMap, latency,
                        true, null, null, providerRefundId);

                String status = asString(respMap.get("refund_status"));
                BigDecimal amount = asDecimal(respMap.get("refund_amount"));
                return new NormalizedRefundStatus(providerRefundId, mapRefundStatus(status), amount,
                        CURRENCY_INR, status, Instant.now());
            }

            throw new ProviderRequestFailedException(PROVIDER,
                    "Refund lookup failed (" + response.statusCode() + "): "
                            + extractProviderMessage(response.body()));
        } catch (ProviderConfigurationException | ProviderRequestFailedException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProviderRequestFailedException(PROVIDER, "Refund lookup interrupted");
        } catch (Exception e) {
            throw new ProviderRequestFailedException(PROVIDER,
                    "Failed to fetch refund status: " + e.getMessage());
        }
    }

    // ─── Signature verification ───────────────────────────────────────────────

    /**
     * Verifies a Cashfree webhook.
     *
     * <p>Signature is {@code Base64(HMAC-SHA256(x-webhook-timestamp + rawBody, clientSecret))}.
     * Both the secret and the timestamp are mandatory; there is no test-mode bypass.
     */
    @Override
    public boolean verifyWebhookSignature(byte[] payload, Map<String, String> headers) {
        PaymentProviderProperties.CashfreeConfig cfg = properties.getCashfree();
        if (cfg == null || !cfg.isConfigured()) {
            log.error("Cannot verify Cashfree webhook: provider is not configured");
            return false;
        }

        String signature = header(headers, "x-webhook-signature");
        String timestamp = header(headers, "x-webhook-timestamp");
        if (isBlank(signature) || isBlank(timestamp) || payload == null || payload.length == 0) {
            log.warn("Cashfree webhook rejected: missing signature, timestamp, or body");
            return false;
        }

        try {
            byte[] timestampBytes = timestamp.getBytes(StandardCharsets.UTF_8);
            byte[] dataToSign = new byte[timestampBytes.length + payload.length];
            System.arraycopy(timestampBytes, 0, dataToSign, 0, timestampBytes.length);
            System.arraycopy(payload, 0, dataToSign, timestampBytes.length, payload.length);

            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(cfg.getSecretKey().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String computed = Base64.getEncoder().encodeToString(mac.doFinal(dataToSign));

            // Constant-time comparison over the raw bytes.
            return MessageDigest.isEqual(computed.getBytes(StandardCharsets.UTF_8),
                    signature.trim().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            log.warn("Error verifying Cashfree webhook signature: {}", e.getMessage());
            return false;
        }
    }

    // ─── Webhook parsing ──────────────────────────────────────────────────────

    @Override
    public NormalizedWebhookEvent parseWebhookEvent(byte[] payload, Map<String, String> headers) {
        try {
            JsonNode root = objectMapper.readTree(payload);
            String payloadStr = new String(payload, StandardCharsets.UTF_8);

            String eventType = root.path("type").asText("UNKNOWN");
            JsonNode data = root.path("data");

            String providerTransactionId = null;
            String providerRefundId = null;
            BigDecimal amount = null;
            String currency = CURRENCY_INR;
            String paymentMethodRaw = null;
            String failureReason = null;
            PaymentStatus paymentStatus = null;
            RefundStatus refundStatus = null;

            JsonNode order = data.path("order");
            if (!order.isMissingNode()) {
                providerTransactionId = textOrNull(order, "order_id");
                currency = order.path("order_currency").asText(currency);
            }

            JsonNode payment = data.path("payment");
            String cfPaymentId = null;
            if (!payment.isMissingNode()) {
                cfPaymentId = textOrNull(payment, "cf_payment_id");
                if (payment.hasNonNull("payment_amount")) {
                    amount = new BigDecimal(payment.path("payment_amount").asText("0.00"))
                            .setScale(2, RoundingMode.HALF_UP);
                }
                currency = payment.path("payment_currency").asText(currency);
                paymentMethodRaw = textOrNull(payment, "payment_group");
                failureReason = textOrNull(payment, "payment_message");
            }

            JsonNode refund = data.path("refund");
            if (!refund.isMissingNode()) {
                providerRefundId = textOrNull(refund, "cf_refund_id");
                if (!notBlank(providerRefundId)) {
                    providerRefundId = textOrNull(refund, "refund_id");
                }
                if (providerTransactionId == null) {
                    providerTransactionId = textOrNull(refund, "order_id");
                }
                if (refund.hasNonNull("refund_amount")) {
                    amount = new BigDecimal(refund.path("refund_amount").asText("0.00"))
                            .setScale(2, RoundingMode.HALF_UP);
                }
                currency = refund.path("refund_currency").asText(currency);
                refundStatus = mapRefundStatus(textOrNull(refund, "refund_status"));
            }

            // Stable dedupe key: event type plus the entity it concerns.
            String entityId = providerRefundId != null ? providerRefundId
                    : (cfPaymentId != null ? cfPaymentId : providerTransactionId);
            String providerEventId = eventType + ":"
                    + (entityId != null ? entityId : UUID.randomUUID());

            switch (eventType) {
                case "PAYMENT_SUCCESS_WEBHOOK" -> paymentStatus = PaymentStatus.CAPTURED;
                case "PAYMENT_FAILED_WEBHOOK", "PAYMENT_USER_DROPPED_WEBHOOK" ->
                        paymentStatus = PaymentStatus.FAILED;
                case "REFUND_STATUS_WEBHOOK" -> {
                    // refundStatus was resolved above from the refund entity.
                }
                default -> log.info("Unhandled Cashfree webhook event type: {}", eventType);
            }

            return new NormalizedWebhookEvent(eventType, providerEventId, providerTransactionId,
                    providerRefundId, amount, currency, paymentStatus, refundStatus,
                    readMap(payloadStr), Instant.now(), paymentMethodRaw, failureReason);
        } catch (Exception e) {
            throw new ProviderRequestFailedException(PROVIDER,
                    "Failed to parse webhook event: " + e.getMessage());
        }
    }

    // ─── HTTP plumbing ────────────────────────────────────────────────────────

    private HttpResponse<String> send(PaymentProviderProperties.CashfreeConfig cfg, String path,
                                      String method, String body, String idempotencyKey)
            throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(cfg.getBaseUrl() + path))
                .timeout(REQUEST_TIMEOUT)
                .header("x-client-id", cfg.getAppId())
                .header("x-client-secret", cfg.getSecretKey())
                .header("x-api-version", cfg.getApiVersion())
                .header("Accept", "application/json");

        if ("POST".equals(method)) {
            builder.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        } else {
            builder.GET();
        }

        if (notBlank(idempotencyKey)) {
            builder.header("x-idempotency-key", idempotencyKey);
        }

        return httpClient.send(builder.build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    // ─── Mapping helpers ──────────────────────────────────────────────────────

    private PaymentStatus mapOrderStatus(String orderStatus) {
        if (orderStatus == null) {
            return PaymentStatus.PENDING;
        }
        return switch (orderStatus.toUpperCase(Locale.ROOT)) {
            case "PAID" -> PaymentStatus.CAPTURED;
            case "ACTIVE" -> PaymentStatus.PENDING;
            case "EXPIRED" -> PaymentStatus.EXPIRED;
            case "TERMINATED" -> PaymentStatus.FAILED;
            default -> PaymentStatus.PENDING;
        };
    }

    private RefundStatus mapRefundStatus(String status) {
        if (status == null) {
            return RefundStatus.REFUND_PROCESSING;
        }
        return switch (status.toUpperCase(Locale.ROOT)) {
            case "SUCCESS" -> RefundStatus.REFUND_COMPLETED;
            case "FAILED", "CANCELLED" -> RefundStatus.REFUND_FAILED;
            default -> RefundStatus.REFUND_PROCESSING;
        };
    }

    private String buildReturnUrl(PaymentProviderProperties.CashfreeConfig cfg, String orderId) {
        String base = cfg.getReturnUrl();
        if (isBlank(base)) {
            return null;
        }
        String separator = base.contains("?") ? "&" : "?";
        return base + separator + "order_id=" + orderId;
    }

    private String customerId(NormalizedPaymentRequest request, String orderId) {
        String bookingId = request.getBookingId();
        String raw = notBlank(bookingId) ? bookingId : "cust_" + orderId;
        // Cashfree customer_id allows alphanumerics and _ - . @
        return raw.replaceAll("[^A-Za-z0-9_.@-]", "_");
    }

    private String sanitizeOrderId(String raw) {
        if (raw == null || raw.isBlank()) {
            return "rc_" + UUID.randomUUID().toString().replace("-", "");
        }
        String cleaned = raw.replaceAll("[^A-Za-z0-9_-]", "-");
        return cleaned.length() > 50 ? cleaned.substring(0, 50) : cleaned;
    }

    /**
     * Cashfree requires a customer phone number on every order. Callers that cannot supply one
     * (guest checkout, or a booking made before a contact number was captured) get a deterministic
     * placeholder that still satisfies Cashfree's format validation, so the customer reaches the
     * gateway's own instrument screen instead of the order being rejected up front.
     */
    private String normalizePhone(String raw) {
        if (notBlank(raw)) {
            String digits = raw.replaceAll("[^0-9]", "");
            // Cashfree accepts 10-digit Indian numbers; strip a leading country code if present.
            if (digits.length() > 10 && digits.startsWith("91")) {
                digits = digits.substring(digits.length() - 10);
            }
            if (digits.length() >= 10) {
                return digits;
            }
        }
        return DEFAULT_CUSTOMER_PHONE;
    }

    /**
     * Cashfree requires a syntactically valid customer email. A missing or malformed address is
     * replaced with a per-order placeholder so the payment can still proceed; the e-ticket itself
     * is delivered from the booking's own contact details, not from this field.
     */
    private String normalizeEmail(String raw, String orderId) {
        if (notBlank(raw) && raw.contains("@") && raw.indexOf('@') > 0
                && raw.indexOf('@') < raw.length() - 1) {
            return raw.trim();
        }
        return "guest+" + sanitizeOrderId(orderId).toLowerCase(Locale.ROOT) + "@railconnect.local";
    }

    private String extractProviderMessage(String body) {
        if (isBlank(body)) {
            return "no response body";
        }
        try {
            JsonNode node = objectMapper.readTree(body);
            if (node.hasNonNull("message")) {
                return node.path("message").asText();
            }
        } catch (Exception e) {
            // fall through to raw truncation
        }
        return body.length() > 500 ? body.substring(0, 500) : body;
    }

    private Map<String, Object> readMap(String json) {
        if (isBlank(json)) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }

    private BigDecimal asDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(String.valueOf(value)).setScale(2, RoundingMode.HALF_UP);
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private String asString(Object value) {
        return value != null ? String.valueOf(value) : null;
    }

    private String textOrNull(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    private boolean isSuccess(int statusCode) {
        return statusCode >= 200 && statusCode < 300;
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

    private static String nullSafe(String v) {
        return v != null ? v : "";
    }

    private static boolean notBlank(String v) {
        return v != null && !v.isBlank();
    }

    private static boolean isBlank(String v) {
        return v == null || v.isBlank();
    }
}
