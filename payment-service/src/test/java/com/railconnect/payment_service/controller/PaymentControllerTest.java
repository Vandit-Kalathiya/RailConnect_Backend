package com.railconnect.payment_service.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.exception.GlobalExceptionHandler;
import com.railconnect.payment_service.dto.InitiatePaymentRequest;
import com.railconnect.payment_service.dto.InitiatePaymentResponse;
import com.railconnect.payment_service.dto.PaymentDto;
import com.railconnect.payment_service.dto.VerifyPaymentRequest;
import com.railconnect.payment_service.service.PaymentOrchestrationService;
import com.railconnect.payment_service.service.RefundOrchestrator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    private MockMvc mockMvc;

    @Mock
    private PaymentOrchestrationService orchestrationService;

    @Mock
    private RefundOrchestrator refundOrchestrator;

    @InjectMocks
    private PaymentController paymentController;

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule());

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(paymentController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /api/v1/payments — initiates payment and returns 201")
    void testInitiatePayment() throws Exception {
        InitiatePaymentRequest request = new InitiatePaymentRequest(
                "booking-1", "2849102847", BigDecimal.valueOf(1850.00), "INR", "RAZORPAY", "idem-123"
        );
        InitiatePaymentResponse response = new InitiatePaymentResponse(
                "pay-1", "booking-1", "2849102847",
                BigDecimal.valueOf(1850.00), "INR", "RAZORPAY", "order_123", "PENDING"
        );

        when(orchestrationService.initiatePayment(any(InitiatePaymentRequest.class), eq("idem-123"), eq("user-1")))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/payments")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1")
                        .header("Idempotency-Key", "idem-123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.gatewayOrderId").value("order_123"));
    }

    @Test
    @DisplayName("POST /api/v1/payments/initiate alias — also returns 201")
    void testInitiatePaymentAlias() throws Exception {
        InitiatePaymentRequest request = new InitiatePaymentRequest(
                "booking-2", "1234567890", BigDecimal.valueOf(500.00), "INR", "CASHFREE", "idem-456"
        );
        InitiatePaymentResponse response = new InitiatePaymentResponse(
                "pay-2", "booking-2", "1234567890",
                BigDecimal.valueOf(500.00), "INR", "CASHFREE", "order_cf_456", "PENDING"
        );

        when(orchestrationService.initiatePayment(any(InitiatePaymentRequest.class), eq("idem-456"), eq("user-2")))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/payments/initiate")
                        .header(SecurityConstants.USER_ID_HEADER, "user-2")
                        .header("Idempotency-Key", "idem-456")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.gatewayOrderId").value("order_cf_456"));
    }

    @Test
    @DisplayName("POST /api/v1/payments/verify — returns 200 with CAPTURED status")
    void testVerifyPayment() throws Exception {
        VerifyPaymentRequest request = new VerifyPaymentRequest("pay-1", "pay_rzp_123", "sig_123");
        PaymentDto response = new PaymentDto(
                "pay-1", "booking-1", "2849102847", "user-1",
                BigDecimal.valueOf(1850.00), "INR", "RAZORPAY",
                "order_123", "pay_rzp_123", "CAPTURED", "CARD",
                Instant.now(), Instant.now()
        );

        when(orchestrationService.verifyPayment(eq("user-1"), any(VerifyPaymentRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/payments/verify")
                        .header(SecurityConstants.USER_ID_HEADER, "user-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("CAPTURED"));
    }
}
