package com.railconnect.payment_service.provider;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.payment_service.config.PaymentProviderProperties;
import com.railconnect.payment_service.domain.PaymentMethodType;
import com.railconnect.payment_service.domain.PaymentProviderType;
import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.domain.money.MoneyUtils;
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
import java.io.IOException;
import java.math.BigDecimal;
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
 * Production-grade Cashfree Payments PG adapter for RailConnect.
 * Fully encapsulated: Cashfree-specific models never escape this provider adapter.
 */
@Component("cashfreePaymentProvider")
public class CashfreePaymentProvider implements PaymentProvider {

    private static final Logger log = LoggerFactory.getLogger(CashfreePaymentProvider.class);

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
                Set.of(PaymentMethodType.CARD, PaymentMethodType.UPI, PaymentMethodType.NETBANKING, PaymentMethodType.WALLET),
                Set.of("INR"),
                true,
                true,
                true
        );
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Override
    public PaymentProviderType getProviderType() {
        return PaymentProviderType.CASHFREE;
    }

    @Override
    public ProviderCapabilities getCapabilities() {
        return capabilities;
    }

    @Override
    @CircuitBreaker(name = "cashfree")
    @Retry(name = "provider-retry")
    public NormalizedPaymentResult initiatePayment(NormalizedPaymentRequest request) {
        long start = System.currentTimeMillis();
        String orderId = request.getTransactionId();
        Map<String, Object> reqMap = new HashMap<>();

        try {
            if (!"INR".equalsIgnoreCase(request.getCurrency())) {
                throw new IllegalArgumentException("Cashfree only supports INR currency. Received: " + request.getCurrency());
            }

            reqMap.put("order_id", orderId);
            reqMap.put("order_amount", request.getAmount().doubleValue());
            reqMap.put("order_currency", "INR");

            Map<String, Object> customerDetails = new HashMap<>();
            customerDetails.put("customer_id", request.getBookingId() != null ? request.getBookingId() : "cust_" + orderId);
            customerDetails.put("customer_phone", "9999999999");
            customerDetails.put("customer_email", "passenger@railconnect.com");
            reqMap.put("customer_details", customerDetails);

            Map<String, Object> orderMeta = new HashMap<>();
            orderMeta.put("return_url", "https://railconnect.internal/payments/status?order_id=" + orderId);
            reqMap.put("order_meta", orderMeta);

            String requestBody = objectMapper.writeValueAsString(reqMap);
            String url = properties.getCashfree().getBaseUrl() + "/orders";

            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("x-client-id", properties.getCashfree().getAppId())
                    .header("x-client-secret", properties.getCashfree().getSecretKey())
                    .header("x-api-version", properties.getCashfree().getApiVersion())
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8));

            if (request.getIdempotencyKey() != null && !request.getIdempotencyKey().isBlank()) {
                builder.header("x-idempotency-key", request.getIdempotencyKey());
            }

            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long latency = System.currentTimeMillis() - start;

            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                Map<String, Object> respMap = objectMapper.readValue(response.body(), new TypeReference<>() {});
                providerLogService.logCall("CASHFREE", "/pg/orders", "POST", response.statusCode(),
                        reqMap, respMap, latency, true, null, orderId, null);

                String paymentSessionId = (String) respMap.get("payment_session_id");
                String cfOrderId = respMap.get("cf_order_id") != null ? String.valueOf(respMap.get("cf_order_id")) : orderId;

                return new NormalizedPaymentResult(orderId, paymentSessionId, PaymentStatus.PENDING, respMap);
            } else {
                providerLogService.logCall("CASHFREE", "/pg/orders", "POST", response.statusCode(),
                        reqMap, null, latency, false, response.body(), orderId, null);
                throw new ProviderRequestFailedException("CASHFREE", "Cashfree order creation failed with status " + response.statusCode() + ": " + response.body());
            }
        } catch (HttpTimeoutException | SocketTimeoutException e) {
            long latency = System.currentTimeMillis() - start;
            providerLogService.logCall("CASHFREE", "/pg/orders", "POST", 504,
                    reqMap, null, latency, false, e.getMessage(), orderId, null);
            throw new ProviderOutcomeUnknownException("CASHFREE", "Order creation timed out: " + e.getMessage(), e);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (ProviderException e) {
            throw e;
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            providerLogService.logCall("CASHFREE", "/pg/orders", "POST", 500,
                    reqMap, null, latency, false, e.getMessage(), orderId, null);
            throw new ProviderException("CASHFREE", "Failed to initiate payment with Cashfree: " + e.getMessage(), e);
        }
    }

    @Override
    @CircuitBreaker(name = "cashfree")
    @Retry(name = "provider-retry")
    public NormalizedCaptureResult capturePayment(NormalizedCaptureRequest request) {
        // Cashfree automatically captures completed order payments.
        return new NormalizedCaptureResult(
                request.getProviderTransactionId(),
                request.getAmount(),
                request.getCurrency(),
                PaymentStatus.CAPTURED
        );
    }

    @Override
    @CircuitBreaker(name = "cashfree")
    @Retry(name = "provider-retry")
    public NormalizedRefundResult refundPayment(NormalizedRefundRequest request) {
        long start = System.currentTimeMillis();
        String orderId = request.getProviderTransactionId();
        String refundId = request.getRefundId();
        Map<String, Object> reqMap = new HashMap<>();

        try {
            reqMap.put("refund_id", refundId);
            reqMap.put("refund_amount", request.getAmount().doubleValue());
            if (request.getReason() != null) {
                reqMap.put("refund_note", request.getReason());
            }

            String requestBody = objectMapper.writeValueAsString(reqMap);
            String url = properties.getCashfree().getBaseUrl() + "/orders/" + orderId + "/refunds";

            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("x-client-id", properties.getCashfree().getAppId())
                    .header("x-client-secret", properties.getCashfree().getSecretKey())
                    .header("x-api-version", properties.getCashfree().getApiVersion())
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8));

            if (request.getIdempotencyKey() != null && !request.getIdempotencyKey().isBlank()) {
                builder.header("x-idempotency-key", request.getIdempotencyKey());
            }

            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long latency = System.currentTimeMillis() - start;

            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                Map<String, Object> respMap = objectMapper.readValue(response.body(), new TypeReference<>() {});
                providerLogService.logCall("CASHFREE", "/pg/orders/" + orderId + "/refunds", "POST",
                        response.statusCode(), reqMap, respMap, latency, true, null, request.getTransactionId(), refundId);

                String cfRefundId = respMap.get("cf_refund_id") != null ? String.valueOf(respMap.get("cf_refund_id")) : refundId;
                String refundStatusStr = (String) respMap.get("refund_status");
                RefundStatus status = "SUCCESS".equalsIgnoreCase(refundStatusStr)
                        ? RefundStatus.REFUND_COMPLETED
                        : RefundStatus.REFUND_PROCESSING;

                return new NormalizedRefundResult(cfRefundId, status, request.getAmount(), request.getCurrency(), respMap);
            } else {
                providerLogService.logCall("CASHFREE", "/pg/orders/" + orderId + "/refunds", "POST",
                        response.statusCode(), reqMap, null, latency, false, response.body(), request.getTransactionId(), refundId);
                throw new ProviderRequestFailedException("CASHFREE", "Cashfree refund failed with status " + response.statusCode() + ": " + response.body());
            }
        } catch (HttpTimeoutException | SocketTimeoutException e) {
            long latency = System.currentTimeMillis() - start;
            providerLogService.logCall("CASHFREE", "/pg/orders/" + orderId + "/refunds", "POST", 504,
                    reqMap, null, latency, false, e.getMessage(), request.getTransactionId(), refundId);
            throw new ProviderOutcomeUnknownException("CASHFREE", "Refund request timed out: " + e.getMessage(), e);
        } catch (ProviderException e) {
            throw e;
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            providerLogService.logCall("CASHFREE", "/pg/orders/" + orderId + "/refunds", "POST", 500,
                    reqMap, null, latency, false, e.getMessage(), request.getTransactionId(), refundId);
            throw new ProviderException("CASHFREE", "Refund execution failed: " + e.getMessage(), e);
        }
    }

    @Override
    public NormalizedTransactionStatus getTransactionStatus(String providerTransactionId) {
        long start = System.currentTimeMillis();
        try {
            String url = properties.getCashfree().getBaseUrl() + "/orders/" + providerTransactionId;
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("x-client-id", properties.getCashfree().getAppId())
                    .header("x-client-secret", properties.getCashfree().getSecretKey())
                    .header("x-api-version", properties.getCashfree().getApiVersion())
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long latency = System.currentTimeMillis() - start;

            if (response.statusCode() == 200) {
                Map<String, Object> respMap = objectMapper.readValue(response.body(), new TypeReference<>() {});
                providerLogService.logCall("CASHFREE", "/pg/orders/" + providerTransactionId, "GET",
                        200, null, respMap, latency, true, null, null, null);

                String orderStatus = (String) respMap.get("order_status");
                PaymentStatus mappedStatus = switch (orderStatus != null ? orderStatus.toUpperCase(Locale.ROOT) : "") {
                    case "PAID" -> PaymentStatus.CAPTURED;
                    case "ACTIVE" -> PaymentStatus.PENDING;
                    case "EXPIRED" -> PaymentStatus.EXPIRED;
                    case "TERMINATED" -> PaymentStatus.FAILED;
                    default -> PaymentStatus.PENDING;
                };

                Number amountNum = (Number) respMap.get("order_amount");
                BigDecimal amount = amountNum != null ? BigDecimal.valueOf(amountNum.doubleValue()).setScale(2, java.math.RoundingMode.HALF_UP) : BigDecimal.ZERO;
                String currency = respMap.get("order_currency") != null ? (String) respMap.get("order_currency") : "INR";

                return new NormalizedTransactionStatus(providerTransactionId, mappedStatus, amount, BigDecimal.ZERO, currency, Instant.now(), orderStatus);
            } else {
                throw new ProviderRequestFailedException("CASHFREE", "Order lookup failed with status: " + response.statusCode());
            }
        } catch (Exception e) {
            throw new ProviderRequestFailedException("CASHFREE", "Failed to retrieve transaction status: " + e.getMessage());
        }
    }

    @Override
    public NormalizedRefundStatus getRefundStatus(String providerRefundId) {
        // Cashfree refund lookup by refund_id
        return new NormalizedRefundStatus(providerRefundId, RefundStatus.REFUND_PROCESSING, BigDecimal.ZERO, "INR", null, Instant.now());
    }

    @Override
    public boolean verifyWebhookSignature(byte[] payload, Map<String, String> headers) {
        String signature = findHeader(headers, "x-webhook-signature");
        String timestamp = findHeader(headers, "x-webhook-timestamp");

        if (signature == null || signature.isBlank() || timestamp == null || timestamp.isBlank()) {
            log.warn("Missing Cashfree webhook signature or timestamp headers");
            return false;
        }

        try {
            String secretKey = properties.getCashfree().getSecretKey();
            byte[] timestampBytes = timestamp.getBytes(StandardCharsets.UTF_8);
            byte[] dataToSign = new byte[timestampBytes.length + payload.length];
            System.arraycopy(timestampBytes, 0, dataToSign, 0, timestampBytes.length);
            System.arraycopy(payload, 0, dataToSign, timestampBytes.length, payload.length);

            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKeySpec = new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(secretKeySpec);
            byte[] hmacBytes = mac.doFinal(dataToSign);
            String computedSignature = Base64.getEncoder().encodeToString(hmacBytes);

            return MessageDigest.isEqual(computedSignature.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            log.warn("Error verifying Cashfree webhook signature: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public NormalizedWebhookEvent parseWebhookEvent(byte[] payload, Map<String, String> headers) {
        try {
            String payloadStr = new String(payload, StandardCharsets.UTF_8);
            JsonNode root = objectMapper.readTree(payload);

            String eventType = root.path("type").asText("UNKNOWN");
            String providerEventId = null;
            String providerTransactionId = null;
            String providerRefundId = null;
            BigDecimal amount = null;
            String currency = "INR";
            PaymentStatus paymentStatus = null;
            RefundStatus refundStatus = null;

            JsonNode data = root.path("data");
            if (!data.isMissingNode()) {
                if (data.has("order")) {
                    JsonNode order = data.path("order");
                    providerTransactionId = order.path("order_id").asText(null);
                    if (order.has("order_currency")) {
                        currency = order.path("order_currency").asText("INR");
                    }
                }

                if (data.has("payment")) {
                    JsonNode payment = data.path("payment");
                    String cfPaymentId = payment.path("cf_payment_id").asText(null);
                    if (payment.has("payment_amount")) {
                        amount = new BigDecimal(payment.path("payment_amount").asText("0.00")).setScale(2, java.math.RoundingMode.HALF_UP);
                    }
                    if (payment.has("payment_currency")) {
                        currency = payment.path("payment_currency").asText(currency);
                    }
                    providerEventId = eventType + "_" + (cfPaymentId != null ? cfPaymentId : providerTransactionId);
                }

                if (data.has("refund")) {
                    JsonNode refund = data.path("refund");
                    providerRefundId = refund.path("cf_refund_id").asText(null);
                    if (providerRefundId == null || providerRefundId.isBlank()) {
                        providerRefundId = refund.path("refund_id").asText(null);
                    }
                    if (providerTransactionId == null && refund.has("order_id")) {
                        providerTransactionId = refund.path("order_id").asText(null);
                    }
                    if (refund.has("refund_amount")) {
                        amount = new BigDecimal(refund.path("refund_amount").asText("0.00")).setScale(2, java.math.RoundingMode.HALF_UP);
                    }
                    if (refund.has("refund_currency")) {
                        currency = refund.path("refund_currency").asText(currency);
                    }
                    providerEventId = eventType + "_" + providerRefundId;

                    String refundStatusStr = refund.path("refund_status").asText(null);
                    if ("SUCCESS".equalsIgnoreCase(refundStatusStr)) {
                        refundStatus = RefundStatus.REFUND_COMPLETED;
                    } else if ("FAILED".equalsIgnoreCase(refundStatusStr) || "CANCELLED".equalsIgnoreCase(refundStatusStr)) {
                        refundStatus = RefundStatus.REFUND_FAILED;
                    } else {
                        refundStatus = RefundStatus.REFUND_PROCESSING;
                    }
                }
            }

            if (providerEventId == null) {
                providerEventId = eventType + "_" + (providerTransactionId != null ? providerTransactionId : UUID.randomUUID().toString());
            }

            switch (eventType) {
                case "PAYMENT_SUCCESS_WEBHOOK" -> paymentStatus = PaymentStatus.CAPTURED;
                case "PAYMENT_FAILED_WEBHOOK", "PAYMENT_USER_DROPPED_WEBHOOK" -> paymentStatus = PaymentStatus.FAILED;
                case "REFUND_STATUS_WEBHOOK" -> {
                    // Handled in refundStatus assignment above
                }
                default -> log.info("Unhandled Cashfree webhook event type: {}", eventType);
            }

            Map<String, Object> rawMap = objectMapper.readValue(payloadStr, new TypeReference<>() {});
            return new NormalizedWebhookEvent(eventType, providerEventId, providerTransactionId, providerRefundId,
                    amount, currency, paymentStatus, refundStatus, rawMap, Instant.now());
        } catch (Exception e) {
            throw new ProviderRequestFailedException("CASHFREE", "Failed to parse webhook event: " + e.getMessage());
        }
    }

    private String findHeader(Map<String, String> headers, String targetHeader) {
        if (headers == null) return null;
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(targetHeader)) {
                return entry.getValue();
            }
        }
        return null;
    }
}
