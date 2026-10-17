package com.railconnect.payment_service.controller;

import com.railconnect.common.dto.ApiResponse;
import com.railconnect.payment_service.service.WebhookIngestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/webhooks")
@Tag(name = "Webhooks", description = "Payment Gateway Webhook Ingestion")
public class WebhookController {

    private final WebhookIngestionService webhookIngestionService;

    public WebhookController(WebhookIngestionService webhookIngestionService) {
        this.webhookIngestionService = webhookIngestionService;
    }

    @PostMapping("/razorpay")
    @Operation(summary = "Handle Razorpay Webhook Events")
    public ResponseEntity<ApiResponse<String>> handleRazorpayWebhook(
            @RequestBody byte[] payload,
            @RequestHeader Map<String, String> headers) {
        String result = webhookIngestionService.ingestWebhook("RAZORPAY", payload, headers);
        return ResponseEntity.ok(ApiResponse.success(result, "Webhook received: " + result));
    }

    @PostMapping("/cashfree")
    @Operation(summary = "Handle Cashfree Webhook Events")
    public ResponseEntity<ApiResponse<String>> handleCashfreeWebhook(
            @RequestBody byte[] payload,
            @RequestHeader Map<String, String> headers) {
        String result = webhookIngestionService.ingestWebhook("CASHFREE", payload, headers);
        return ResponseEntity.ok(ApiResponse.success(result, "Webhook received: " + result));
    }
}
