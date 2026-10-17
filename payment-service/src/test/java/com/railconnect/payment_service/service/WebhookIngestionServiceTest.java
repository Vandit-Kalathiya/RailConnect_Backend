package com.railconnect.payment_service.service;

import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.entity.PaymentRefund;
import com.railconnect.payment_service.entity.PaymentTransaction;
import com.railconnect.payment_service.entity.WebhookEvent;
import com.railconnect.payment_service.exception.InvalidWebhookSignatureException;
import com.railconnect.payment_service.provider.NormalizedWebhookEvent;
import com.railconnect.payment_service.provider.PaymentProvider;
import com.railconnect.payment_service.provider.PaymentProviderRegistry;
import com.railconnect.payment_service.repository.PaymentRefundRepository;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import com.railconnect.payment_service.repository.WebhookEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebhookIngestionServiceTest {

    @Mock
    private PaymentProviderRegistry providerRegistry;

    @Mock
    private WebhookEventRepository webhookEventRepository;

    @Mock
    private PaymentTransactionRepository transactionRepository;

    @Mock
    private PaymentRefundRepository refundRepository;

    @Mock
    private PaymentOutboxService outboxService;

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private PaymentProvider razorpayProvider;

    private WebhookIngestionService webhookService;

    @BeforeEach
    void setUp() {
        webhookService = new WebhookIngestionService(
                providerRegistry,
                webhookEventRepository,
                transactionRepository,
                refundRepository,
                outboxService,
                kafkaTemplate
        );
    }

    @Test
    @DisplayName("Throws InvalidWebhookSignatureException when HMAC verification fails")
    void invalidSignatureThrows() {
        when(providerRegistry.getProvider("RAZORPAY")).thenReturn(razorpayProvider);
        when(razorpayProvider.verifyWebhookSignature(any(), any())).thenReturn(false);

        byte[] payload = "{}".getBytes();
        Map<String, String> headers = Map.of("x-razorpay-signature", "invalid");

        assertThatThrownBy(() -> webhookService.ingestWebhook("RAZORPAY", payload, headers))
                .isInstanceOf(InvalidWebhookSignatureException.class);

        verify(webhookEventRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Returns DUPLICATE and skips processing when event was already received")
    void duplicateEventIgnored() {
        when(providerRegistry.getProvider("RAZORPAY")).thenReturn(razorpayProvider);
        when(razorpayProvider.verifyWebhookSignature(any(), any())).thenReturn(true);
        when(razorpayProvider.getProviderType()).thenReturn(com.railconnect.payment_service.domain.PaymentProviderType.RAZORPAY);

        NormalizedWebhookEvent normEvent = new NormalizedWebhookEvent(
                "payment.captured", "evt_123", "pay_abc", null,
                new BigDecimal("500.00"), "INR", PaymentStatus.CAPTURED, null, Map.of(), Instant.now()
        );
        when(razorpayProvider.parseWebhookEvent(any(), any())).thenReturn(normEvent);

        WebhookEvent existing = new WebhookEvent();
        existing.setProviderEventId("evt_123");
        when(webhookEventRepository.findByProviderAndProviderEventId("RAZORPAY", "evt_123"))
                .thenReturn(Optional.of(existing));

        String result = webhookService.ingestWebhook("RAZORPAY", "{}".getBytes(), Map.of());

        assertThat(result).isEqualTo("DUPLICATE");
        verify(webhookEventRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Processes new webhook event and persists WebhookEvent entity")
    void ingestsNewEventSuccessfully() {
        when(providerRegistry.getProvider("RAZORPAY")).thenReturn(razorpayProvider);
        when(razorpayProvider.verifyWebhookSignature(any(), any())).thenReturn(true);
        when(razorpayProvider.getProviderType()).thenReturn(com.railconnect.payment_service.domain.PaymentProviderType.RAZORPAY);

        NormalizedWebhookEvent normEvent = new NormalizedWebhookEvent(
                "payment.captured", "evt_new", "pay_abc", null,
                new BigDecimal("500.00"), "INR", PaymentStatus.CAPTURED, null, Map.of(), Instant.now()
        );
        when(razorpayProvider.parseWebhookEvent(any(), any())).thenReturn(normEvent);
        when(webhookEventRepository.findByProviderAndProviderEventId("RAZORPAY", "evt_new"))
                .thenReturn(Optional.empty());

        String result = webhookService.ingestWebhook("RAZORPAY", "{}".getBytes(), Map.of());

        assertThat(result).isEqualTo("ACCEPTED");
        verify(webhookEventRepository).saveAndFlush(any());
        verify(kafkaTemplate).send(any(), any(), any());
    }
}
