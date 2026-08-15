package com.railconnect.payment_service.service;

import com.railconnect.payment_service.dto.InitiatePaymentRequest;
import com.railconnect.payment_service.dto.InitiatePaymentResponse;
import com.railconnect.payment_service.dto.PaymentDto;
import com.railconnect.payment_service.dto.RefundDto;
import com.railconnect.payment_service.dto.RefundRequest;
import com.railconnect.payment_service.dto.VerifyPaymentRequest;
import com.railconnect.payment_service.dto.WebhookPayload;

import java.util.List;

public interface PaymentService {
    InitiatePaymentResponse initiatePayment(String userId, InitiatePaymentRequest request);
    PaymentDto verifyPayment(String userId, VerifyPaymentRequest request);
    RefundDto processRefund(RefundRequest request);
    void handleWebhook(WebhookPayload webhookPayload);
    PaymentDto getPaymentById(String id);
    List<PaymentDto> getPaymentsByBookingId(String bookingId);
}
