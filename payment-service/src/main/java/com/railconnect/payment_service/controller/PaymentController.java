package com.railconnect.payment_service.controller;

import com.railconnect.common.annotation.RequireRoles;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.dto.ApiResponse;
import com.railconnect.payment_service.dto.InitiatePaymentRequest;
import com.railconnect.payment_service.dto.InitiatePaymentResponse;
import com.railconnect.payment_service.dto.PaymentDto;
import com.railconnect.payment_service.dto.RefundDto;
import com.railconnect.payment_service.dto.RefundRequest;
import com.railconnect.payment_service.provider.ProviderCapabilities;
import com.railconnect.payment_service.service.PaymentOrchestrationService;
import com.railconnect.payment_service.service.RefundOrchestrator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Production payment REST controller.
 * Delegates entirely to {@link PaymentOrchestrationService} and {@link RefundOrchestrator}.
 */
@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments", description = "Production-grade Payment Orchestration & Refund Endpoints")
public class PaymentController {

    private final PaymentOrchestrationService orchestrationService;
    private final RefundOrchestrator refundOrchestrator;

    public PaymentController(PaymentOrchestrationService orchestrationService,
                             RefundOrchestrator refundOrchestrator) {
        this.orchestrationService = orchestrationService;
        this.refundOrchestrator = refundOrchestrator;
    }

    // ─── Payment Initiation ───────────────────────────────────────────────────

    @PostMapping
    @Operation(summary = "Initiate Payment with Idempotency")
    public ResponseEntity<ApiResponse<InitiatePaymentResponse>> initiatePayment(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false, defaultValue = "ANONYMOUS") String userId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody InitiatePaymentRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        InitiatePaymentResponse response = orchestrationService.initiatePayment(request, idempotencyKey, userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Payment initiated successfully", correlationId));
    }

    @PostMapping("/initiate")
    @Operation(summary = "Initiate Payment (alias endpoint)")
    public ResponseEntity<ApiResponse<InitiatePaymentResponse>> initiatePaymentAlias(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false, defaultValue = "ANONYMOUS") String userId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody InitiatePaymentRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        return initiatePayment(userId, idempotencyKey, request, correlationId);
    }

    // ─── Payment Verification ─────────────────────────────────────────────────

    @PostMapping("/verify")
    @Operation(summary = "Verify Payment Signature")
    public ResponseEntity<ApiResponse<PaymentDto>> verifyPayment(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false, defaultValue = "ANONYMOUS") String userId,
            @Valid @RequestBody com.railconnect.payment_service.dto.VerifyPaymentRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        PaymentDto paymentDto = orchestrationService.verifyPayment(userId, request);
        return ResponseEntity.ok(ApiResponse.success(paymentDto, "Payment verified successfully", correlationId));
    }

    // ─── Payment Queries ──────────────────────────────────────────────────────

    @GetMapping("/{id}")
    @Operation(summary = "Get Payment Details by Transaction ID")
    public ResponseEntity<ApiResponse<PaymentDto>> getPaymentById(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        PaymentDto payment = orchestrationService.getTransaction(id);
        return ResponseEntity.ok(ApiResponse.success(payment, "Payment retrieved successfully", correlationId));
    }

    @GetMapping("/booking/{bookingId}")
    @Operation(summary = "Get Payments by Booking ID")
    public ResponseEntity<ApiResponse<List<PaymentDto>>> getPaymentsByBookingId(
            @PathVariable String bookingId,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<PaymentDto> payments = orchestrationService.getPaymentsByBookingId(bookingId);
        return ResponseEntity.ok(ApiResponse.success(payments, "Booking payments retrieved successfully", correlationId));
    }

    @GetMapping("/pnr/{pnr}")
    @Operation(summary = "Get Payments by PNR")
    public ResponseEntity<ApiResponse<List<PaymentDto>>> getPaymentsByPnr(
            @PathVariable String pnr,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<PaymentDto> payments = orchestrationService.getPaymentsByPnr(pnr);
        return ResponseEntity.ok(ApiResponse.success(payments, "PNR payments retrieved successfully", correlationId));
    }

    // ─── Provider Info ────────────────────────────────────────────────────────

    @GetMapping("/providers")
    @Operation(summary = "Get Capabilities of Registered Payment Providers")
    public ResponseEntity<ApiResponse<List<ProviderCapabilities>>> getProviderCapabilities(
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<ProviderCapabilities> capabilities = orchestrationService.getAllCapabilities();
        return ResponseEntity.ok(ApiResponse.success(capabilities, "Provider capabilities retrieved", correlationId));
    }

    // ─── Refunds ──────────────────────────────────────────────────────────────

    @PostMapping("/refund")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_SUPPORT, SecurityConstants.ROLE_SYSTEM})
    @Operation(summary = "Request Refund for Payment")
    public ResponseEntity<ApiResponse<RefundDto>> processRefund(
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false, defaultValue = "SYSTEM") String actor,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RefundRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        RefundDto refund = refundOrchestrator.requestRefund(request, actor, idempotencyKey);
        return ResponseEntity.ok(ApiResponse.success(refund, "Refund requested successfully", correlationId));
    }

    @PostMapping("/{id}/refunds")
    @RequireRoles({SecurityConstants.ROLE_ADMIN, SecurityConstants.ROLE_SUPPORT, SecurityConstants.ROLE_SYSTEM})
    @Operation(summary = "Request Refund for Payment by ID")
    public ResponseEntity<ApiResponse<RefundDto>> processRefundById(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.USER_ID_HEADER, required = false, defaultValue = "SYSTEM") String actor,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RefundRequest request,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        request.setPaymentId(id);
        RefundDto refund = refundOrchestrator.requestRefund(request, actor, idempotencyKey);
        return ResponseEntity.ok(ApiResponse.success(refund, "Refund requested successfully", correlationId));
    }

    @GetMapping("/{id}/refunds")
    @Operation(summary = "Get Refunds for Payment")
    public ResponseEntity<ApiResponse<List<RefundDto>>> getRefundsForPayment(
            @PathVariable String id,
            @RequestHeader(value = SecurityConstants.CORRELATION_ID_HEADER, required = false) String correlationId) {
        List<RefundDto> refunds = refundOrchestrator.getRefundsByTransactionId(id);
        return ResponseEntity.ok(ApiResponse.success(refunds, "Refunds retrieved successfully", correlationId));
    }
}
