package com.railconnect.payment_service.service;

import com.railconnect.payment_service.dto.InitiatePaymentRequest;
import com.railconnect.payment_service.dto.InitiatePaymentResponse;
import com.railconnect.payment_service.dto.PaymentDto;
import com.railconnect.payment_service.dto.VerifyPaymentRequest;
import com.railconnect.payment_service.entity.Payment;
import com.railconnect.payment_service.event.PaymentEventPublisher;
import com.railconnect.payment_service.repository.PaymentRepository;
import com.railconnect.payment_service.repository.PaymentWebhookRepository;
import com.railconnect.payment_service.repository.RefundRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private RefundRepository refundRepository;

    @Mock
    private PaymentWebhookRepository webhookRepository;

    @Mock
    private PaymentGatewayAdapter gatewayAdapter;

    @Mock
    private PaymentEventPublisher eventPublisher;

    @InjectMocks
    private PaymentServiceImpl paymentService;

    private Payment samplePayment;

    @BeforeEach
    void setUp() {
        samplePayment = new Payment(
                "pay-1", "booking-1", "2849102847", "user-1",
                BigDecimal.valueOf(1850.00), "INR", "RAZORPAY", "INITIATED", "idem-123"
        );
    }

    @Test
    void testInitiatePaymentSuccess() {
        InitiatePaymentRequest request = new InitiatePaymentRequest(
                "booking-1", "2849102847", BigDecimal.valueOf(1850.00), "INR", "RAZORPAY", "idem-123"
        );

        when(gatewayAdapter.createOrder(any(), eq(BigDecimal.valueOf(1850.00)), eq("INR")))
                .thenReturn("order_rzp_123");
        when(paymentRepository.save(any(Payment.class))).thenReturn(samplePayment);

        InitiatePaymentResponse response = paymentService.initiatePayment("user-1", request);

        assertNotNull(response);
        assertEquals("2849102847", response.getPnr());
        verify(eventPublisher, times(1)).publishPaymentInitiated(eq("pay-1"), any());
    }

    @Test
    void testVerifyPaymentSuccess() {
        when(paymentRepository.findById("pay-1")).thenReturn(Optional.of(samplePayment));
        when(gatewayAdapter.verifyPaymentSignature(eq("pay-1"), eq("pay_gateway_123"), eq("sig_123")))
                .thenReturn(true);
        when(paymentRepository.save(any(Payment.class))).thenReturn(samplePayment);

        VerifyPaymentRequest request = new VerifyPaymentRequest("pay-1", "pay_gateway_123", "sig_123");
        PaymentDto result = paymentService.verifyPayment("user-1", request);

        assertNotNull(result);
        assertEquals("SUCCESS", samplePayment.getStatus());
        verify(eventPublisher, times(1)).publishPaymentSucceeded(eq("2849102847"), any());
    }
}
