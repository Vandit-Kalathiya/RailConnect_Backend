package com.railconnect.payment_service.provider;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.payment_service.config.PaymentProviderProperties;
import com.railconnect.payment_service.domain.PaymentMethodType;
import com.railconnect.payment_service.domain.PaymentProviderType;
import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.domain.money.MoneyUtils;
import com.railconnect.payment_service.exception.InvalidWebhookSignatureException;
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

@Component
public class RazorpayPaymentProvider implements PaymentProvider {

    private static final Logger log = LoggerFactory.getLogger(RazorpayPaymentProvider.class);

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
                Set.of(PaymentMethodType.UPI, PaymentMethodType.NET_BANKING, PaymentMethodType.CARD, PaymentMethodType.WALLET),
                Set.of("INR"),
                true,
                true,
                true
        );
    }

    private RazorpayClient getClient() throws RazorpayException {
        return new RazorpayClient(
                properties.getRazorpay().getKeyId(),
                properties.getRazorpay().getKeySecret()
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

    @Override
    @CircuitBreaker(name = "razorpay")
    @Retry(name = "provider-retry")
    public NormalizedPaymentResult initiatePayment(NormalizedPaymentRequest request) {
        long start = System.currentTimeMillis();
        Map<String, Object> reqMap = new HashMap<>();
        try {
            long amountPaise = MoneyUtils.toMinorUnits(request.getAmount(), request.getCurrency());
            reqMap.put("amount", amountPaise);
            reqMap.put("currency", request.getCurrency());
            reqMap.put("receipt", request.getTransactionId());

            JSONObject notes = new JSONObject();
            notes.put("transactionId", request.getTransactionId());
            notes.put("bookingId", request.getBookingId());
            reqMap.put("notes", notes);

            JSONObject orderRequest = new JSONObject(reqMap);
            RazorpayClient client = getClient();
            Order order = client.orders.create(orderRequest);

            long latency = System.currentTimeMillis() - start;
            Map<String, Object> respMap = objectMapper.readValue(order.toString(), new TypeReference<>() {});
            providerLogService.logCall("RAZORPAY", "/orders", "POST", 200, reqMap, respMap, latency, true, null, request.getTransactionId(), null);

            String orderId = order.get("id");
            return new NormalizedPaymentResult(orderId, orderId, PaymentStatus.PENDING, respMap);
        } catch (RazorpayException e) {
            long latency = System.currentTimeMillis() - start;
            if (e.getCause() instanceof SocketTimeoutException || (e.getMessage() != null && e.getMessage().toLowerCase().contains("timeout"))) {
                providerLogService.logCall("RAZORPAY", "/orders", "POST", 504, reqMap, null, latency, false, e.getMessage(), request.getTransactionId(), null);
                throw new ProviderOutcomeUnknownException("RAZORPAY", "POST /orders timed out: " + e.getMessage(), e);
            }
            providerLogService.logCall("RAZORPAY", "/orders", "POST", 500, reqMap, null, latency, false, e.getMessage(), request.getTransactionId(), null);
            throw new ProviderRequestFailedException("RAZORPAY", e.getMessage());
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            providerLogService.logCall("RAZORPAY", "/orders", "POST", 500, reqMap, null, latency, false, e.getMessage(), request.getTransactionId(), null);
            throw new ProviderException("RAZORPAY", "Failed to initiate payment: " + e.getMessage(), e);
        }
    }

    @Override
    @CircuitBreaker(name = "razorpay")
    @Retry(name = "provider-retry")
    public NormalizedCaptureResult capturePayment(NormalizedCaptureRequest request) {
        long start = System.currentTimeMillis();
        Map<String, Object> reqMap = new HashMap<>();
        try {
            long amountPaise = MoneyUtils.toMinorUnits(request.getAmount(), request.getCurrency());
            reqMap.put("amount", amountPaise);
            reqMap.put("currency", request.getCurrency());

            JSONObject captureRequest = new JSONObject(reqMap);
            RazorpayClient client = getClient();
            Payment payment = client.payments.capture(request.getProviderTransactionId(), captureRequest);

            long latency = System.currentTimeMillis() - start;
            Map<String, Object> respMap = objectMapper.readValue(payment.toString(), new TypeReference<>() {});
            providerLogService.logCall("RAZORPAY", "/payments/" + request.getProviderTransactionId() + "/capture", "POST", 200, reqMap, respMap, latency, true, null, null, null);

            return new NormalizedCaptureResult(payment.get("id"), request.getAmount(), request.getCurrency(), PaymentStatus.CAPTURED);
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            if (e.getCause() instanceof SocketTimeoutException || (e.getMessage() != null && e.getMessage().toLowerCase().contains("timeout"))) {
                providerLogService.logCall("RAZORPAY", "/payments/" + request.getProviderTransactionId() + "/capture", "POST", 504, reqMap, null, latency, false, e.getMessage(), null, null);
                throw new ProviderOutcomeUnknownException("RAZORPAY", "Payment capture timed out: " + e.getMessage(), e);
            }
            providerLogService.logCall("RAZORPAY", "/payments/" + request.getProviderTransactionId() + "/capture", "POST", 500, reqMap, null, latency, false, e.getMessage(), null, null);
            throw new ProviderRequestFailedException("RAZORPAY", "Capture failed: " + e.getMessage());
        }
    }

    @Override
    @CircuitBreaker(name = "razorpay")
    @Retry(name = "provider-retry")
    public NormalizedRefundResult refundPayment(NormalizedRefundRequest request) {
        long start = System.currentTimeMillis();
        Map<String, Object> reqMap = new HashMap<>();
        try {
            long amountPaise = MoneyUtils.toMinorUnits(request.getAmount(), request.getCurrency());
            reqMap.put("amount", amountPaise);
            reqMap.put("reverse_all", 0);

            JSONObject notes = new JSONObject();
            notes.put("transactionId", request.getTransactionId());
            notes.put("refundId", request.getRefundId());
            notes.put("reason", request.getReason() != null ? request.getReason() : "User Requested");
            reqMap.put("notes", notes);

            JSONObject refundRequest = new JSONObject(reqMap);
            RazorpayClient client = getClient();
            Refund refund = client.payments.refund(request.getProviderTransactionId(), refundRequest);

            long latency = System.currentTimeMillis() - start;
            Map<String, Object> respMap = objectMapper.readValue(refund.toString(), new TypeReference<>() {});
            providerLogService.logCall("RAZORPAY", "/payments/" + request.getProviderTransactionId() + "/refund", "POST", 200, reqMap, respMap, latency, true, null, request.getTransactionId(), request.getRefundId());

            String refundId = refund.get("id");
            String statusStr = refund.has("status") ? refund.get("status").toString() : "processed";
            RefundStatus refundStatus = "processed".equalsIgnoreCase(statusStr) ? RefundStatus.REFUND_COMPLETED : RefundStatus.REFUND_PROCESSING;

            return new NormalizedRefundResult(refundId, refundStatus, request.getAmount(), request.getCurrency(), respMap);
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            if (e.getCause() instanceof SocketTimeoutException || (e.getMessage() != null && e.getMessage().toLowerCase().contains("timeout"))) {
                providerLogService.logCall("RAZORPAY", "/payments/" + request.getProviderTransactionId() + "/refund", "POST", 504, reqMap, null, latency, false, e.getMessage(), request.getTransactionId(), request.getRefundId());
                throw new ProviderOutcomeUnknownException("RAZORPAY", "Refund call timed out: " + e.getMessage(), e);
            }
            providerLogService.logCall("RAZORPAY", "/payments/" + request.getProviderTransactionId() + "/refund", "POST", 500, reqMap, null, latency, false, e.getMessage(), request.getTransactionId(), request.getRefundId());
            throw new ProviderRequestFailedException("RAZORPAY", "Refund failed: " + e.getMessage());
        }
    }

    @Override
    public NormalizedTransactionStatus getTransactionStatus(String providerTransactionId) {
        long start = System.currentTimeMillis();
        try {
            RazorpayClient client = getClient();
            if (providerTransactionId.startsWith("order_")) {
                Order order = client.orders.fetch(providerTransactionId);
                long latency = System.currentTimeMillis() - start;
                Map<String, Object> respMap = objectMapper.readValue(order.toString(), new TypeReference<>() {});
                providerLogService.logCall("RAZORPAY", "/orders/" + providerTransactionId, "GET", 200, null, respMap, latency, true, null, null, null);

                String status = order.get("status");
                PaymentStatus mappedStatus = switch (status.toLowerCase()) {
                    case "paid" -> PaymentStatus.CAPTURED;
                    case "attempted" -> PaymentStatus.PENDING;
                    default -> PaymentStatus.PENDING;
                };
                BigDecimal amount = MoneyUtils.fromMinorUnits(((Number) order.get("amount")).longValue(), order.get("currency"));
                return new NormalizedTransactionStatus(providerTransactionId, mappedStatus, amount, BigDecimal.ZERO, order.get("currency"), Instant.now(), status);
            } else {
                Payment payment = client.payments.fetch(providerTransactionId);
                long latency = System.currentTimeMillis() - start;
                Map<String, Object> respMap = objectMapper.readValue(payment.toString(), new TypeReference<>() {});
                providerLogService.logCall("RAZORPAY", "/payments/" + providerTransactionId, "GET", 200, null, respMap, latency, true, null, null, null);

                String status = payment.get("status");
                PaymentStatus mappedStatus = switch (status.toLowerCase()) {
                    case "captured" -> PaymentStatus.CAPTURED;
                    case "authorized" -> PaymentStatus.AUTHORIZED;
                    case "failed" -> PaymentStatus.FAILED;
                    case "refunded" -> PaymentStatus.REFUNDED;
                    default -> PaymentStatus.PENDING;
                };
                BigDecimal amount = MoneyUtils.fromMinorUnits(((Number) payment.get("amount")).longValue(), payment.get("currency"));
                return new NormalizedTransactionStatus(providerTransactionId, mappedStatus, amount, BigDecimal.ZERO, payment.get("currency"), Instant.now(), status);
            }
        } catch (Exception e) {
            throw new ProviderRequestFailedException("RAZORPAY", "Failed to fetch transaction status: " + e.getMessage());
        }
    }

    @Override
    public NormalizedRefundStatus getRefundStatus(String providerRefundId) {
        try {
            RazorpayClient client = getClient();
            Refund refund = client.refunds.fetch(providerRefundId);
            String status = refund.has("status") ? refund.get("status").toString() : "processed";
            RefundStatus mappedStatus = "processed".equalsIgnoreCase(status) ? RefundStatus.REFUND_COMPLETED : RefundStatus.REFUND_PROCESSING;
            BigDecimal amount = MoneyUtils.fromMinorUnits(((Number) refund.get("amount")).longValue(), refund.get("currency"));
            return new NormalizedRefundStatus(providerRefundId, mappedStatus, amount, refund.get("currency"), null, Instant.now());
        } catch (Exception e) {
            throw new ProviderRequestFailedException("RAZORPAY", "Failed to fetch refund status: " + e.getMessage());
        }
    }

    @Override
    public boolean verifyWebhookSignature(byte[] payload, Map<String, String> headers) {
        String signature = headers.get("x-razorpay-signature");
        if (signature == null || signature.isBlank()) {
            return false;
        }
        try {
            String payloadString = new String(payload, StandardCharsets.UTF_8);
            return Utils.verifyWebhookSignature(payloadString, signature, properties.getRazorpay().getWebhookSecret());
        } catch (RazorpayException e) {
            log.warn("Razorpay webhook signature verification failed: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public NormalizedWebhookEvent parseWebhookEvent(byte[] payload, Map<String, String> headers) {
        try {
            String payloadString = new String(payload, StandardCharsets.UTF_8);
            JSONObject json = new JSONObject(payloadString);

            String eventType = json.optString("event");
            JSONObject payloadObj = json.getJSONObject("payload");

            String providerEventId = json.optString("account_id", "rzp") + "_" + json.optLong("created_at", System.currentTimeMillis());
            String providerTransactionId = null;
            String providerRefundId = null;
            BigDecimal amount = null;
            String currency = "INR";
            PaymentStatus paymentStatus = null;
            RefundStatus refundStatus = null;

            if (payloadObj.has("payment")) {
                JSONObject paymentObj = payloadObj.getJSONObject("payment").getJSONObject("entity");
                providerTransactionId = paymentObj.optString("id");
                long amtPaise = paymentObj.optLong("amount", 0);
                currency = paymentObj.optString("currency", "INR");
                amount = MoneyUtils.fromMinorUnits(amtPaise, currency);
            }

            if (payloadObj.has("refund")) {
                JSONObject refundObj = payloadObj.getJSONObject("refund").getJSONObject("entity");
                providerRefundId = refundObj.optString("id");
                if (providerTransactionId == null) {
                    providerTransactionId = refundObj.optString("payment_id");
                }
                long amtPaise = refundObj.optLong("amount", 0);
                currency = refundObj.optString("currency", "INR");
                amount = MoneyUtils.fromMinorUnits(amtPaise, currency);
            }

            switch (eventType) {
                case "payment.authorized" -> paymentStatus = PaymentStatus.AUTHORIZED;
                case "payment.captured" -> paymentStatus = PaymentStatus.CAPTURED;
                case "payment.failed" -> paymentStatus = PaymentStatus.FAILED;
                case "refund.processed" -> {
                    refundStatus = RefundStatus.REFUND_COMPLETED;
                    paymentStatus = PaymentStatus.REFUNDED;
                }
                case "refund.failed" -> refundStatus = RefundStatus.REFUND_FAILED;
                default -> log.info("Unhandled Razorpay webhook event type: {}", eventType);
            }

            Map<String, Object> rawMap = objectMapper.readValue(payloadString, new TypeReference<>() {});
            return new NormalizedWebhookEvent(eventType, providerEventId, providerTransactionId, providerRefundId,
                    amount, currency, paymentStatus, refundStatus, rawMap, Instant.now());
        } catch (Exception e) {
            throw new ProviderRequestFailedException("RAZORPAY", "Failed to parse webhook event: " + e.getMessage());
        }
    }

    private PaymentMethodType mapMethod(String method) {
        if (method == null) return PaymentMethodType.OTHER;
        return switch (method.toLowerCase()) {
            case "upi" -> PaymentMethodType.UPI;
            case "netbanking" -> PaymentMethodType.NET_BANKING;
            case "card" -> PaymentMethodType.CARD;
            case "wallet" -> PaymentMethodType.WALLET;
            default -> PaymentMethodType.OTHER;
        };
    }
}
