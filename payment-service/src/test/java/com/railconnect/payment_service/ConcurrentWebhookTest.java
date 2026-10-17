package com.railconnect.payment_service;

import com.railconnect.common.constant.KafkaTopics;
import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.entity.WebhookEvent;
import com.railconnect.payment_service.provider.NormalizedWebhookEvent;
import com.railconnect.payment_service.provider.PaymentProvider;
import com.railconnect.payment_service.provider.PaymentProviderRegistry;
import com.railconnect.payment_service.repository.PaymentRefundRepository;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import com.railconnect.payment_service.repository.WebhookEventRepository;
import com.railconnect.payment_service.service.PaymentOutboxService;
import com.railconnect.payment_service.service.WebhookIngestionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.core.KafkaTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConcurrentWebhookTest {

    @Mock
    private WebhookEventRepository webhookEventRepository;

    @Mock
    private PaymentTransactionRepository transactionRepository;

    @Mock
    private PaymentRefundRepository refundRepository;

    @Mock
    private PaymentOutboxService outboxService;

    @Mock
    private PaymentProviderRegistry providerRegistry;

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private PaymentProvider provider;

    @Test
    @DisplayName("Concurrent duplicate webhook deliveries are safely deduplicated without dual processing")
    void testConcurrentWebhookDeduplication() throws Exception {
        WebhookIngestionService webhookIngestionService = new WebhookIngestionService(
                providerRegistry,
                webhookEventRepository,
                transactionRepository,
                refundRepository,
                outboxService,
                kafkaTemplate
        );

        byte[] payload = "{\"event\":\"payment.captured\"}".getBytes();
        Map<String, String> headers = Map.of("x-razorpay-signature", "valid_sig");

        when(providerRegistry.getProvider("RAZORPAY")).thenReturn(provider);
        when(provider.verifyWebhookSignature(any(), any())).thenReturn(true);
        when(provider.getProviderType()).thenReturn(com.railconnect.payment_service.domain.PaymentProviderType.RAZORPAY);

        NormalizedWebhookEvent normEvent = new NormalizedWebhookEvent(
                "payment.captured", "evt_race_1", "pay_123", "order_123",
                new BigDecimal("500.00"), "INR", PaymentStatus.CAPTURED, null, Map.of(), Instant.now()
        );
        when(provider.parseWebhookEvent(any(), any())).thenReturn(normEvent);
        when(webhookEventRepository.findByProviderAndProviderEventId("RAZORPAY", "evt_race_1"))
                .thenReturn(Optional.empty());

        // Simulate DB race condition: First insert succeeds, second throws DataIntegrityViolationException
        AtomicInteger callCount = new AtomicInteger(0);
        when(webhookEventRepository.saveAndFlush(any(WebhookEvent.class))).thenAnswer(invocation -> {
            if (callCount.getAndIncrement() == 0) {
                return invocation.getArgument(0);
            }
            throw new DataIntegrityViolationException("duplicate key value violates unique constraint idx_webhook_provider_event");
        });

        int threadCount = 2;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    webhookIngestionService.ingestWebhook("RAZORPAY", payload, headers);
                } catch (Exception ignored) {
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        boolean completed = doneLatch.await(5, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(completed).isTrue();
        // Kafka topic should only receive 1 event despite concurrent delivery attempts
        verify(kafkaTemplate, times(1)).send(eq(KafkaTopics.PAYMENT_WEBHOOK_EVENTS), any(), any());
    }
}
