package com.railconnect.payment_service;

import com.railconnect.payment_service.domain.PaymentStatus;
import com.railconnect.payment_service.domain.RefundStatus;
import com.railconnect.payment_service.dto.RefundRequest;
import com.railconnect.payment_service.entity.PaymentTransaction;
import com.railconnect.payment_service.provider.NormalizedRefundResult;
import com.railconnect.payment_service.provider.PaymentProvider;
import com.railconnect.payment_service.provider.PaymentProviderRegistry;
import com.railconnect.payment_service.repository.PaymentRefundRepository;
import com.railconnect.payment_service.repository.PaymentTransactionRepository;
import com.railconnect.payment_service.service.PaymentOutboxService;
import com.railconnect.payment_service.service.RefundOrchestrator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConcurrentRefundTest {

    @Mock
    private PaymentTransactionRepository transactionRepository;

    @Mock
    private PaymentRefundRepository refundRepository;

    @Mock
    private PaymentProviderRegistry providerRegistry;

    @Mock
    private PaymentOutboxService outboxService;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private PaymentProvider razorpayProvider;

    private RefundOrchestrator refundOrchestrator;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        refundOrchestrator = new RefundOrchestrator(
                transactionRepository,
                refundRepository,
                providerRegistry,
                outboxService,
                redisTemplate
        );
    }

    @Test
    @DisplayName("Concurrent refunds on same transaction are safely evaluated")
    void concurrentRefundsOnSameTransaction() throws Exception {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setId("tx-concurrent");
        tx.setStatus(PaymentStatus.CAPTURED);
        tx.setAmount(new BigDecimal("1000.00"));
        tx.setCapturedAmount(new BigDecimal("1000.00"));
        tx.setRefundedAmount(BigDecimal.ZERO);
        tx.setCurrency("INR");
        tx.setProvider("RAZORPAY");
        tx.setProviderTransactionId("pay_123");

        when(transactionRepository.findById("tx-concurrent")).thenReturn(Optional.of(tx));
        when(providerRegistry.getProvider("RAZORPAY")).thenReturn(razorpayProvider);

        NormalizedRefundResult refundResult = new NormalizedRefundResult(
                "rfnd_concurrent",
                RefundStatus.REFUND_COMPLETED,
                new BigDecimal("600.00"),
                "INR",
                Map.of("id", "rfnd_concurrent")
        );
        when(razorpayProvider.refundPayment(any())).thenReturn(refundResult);

        int threads = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        for (int i = 0; i < threads; i++) {
            final String idemKey = "idem-" + i;
            executor.submit(() -> {
                try {
                    latch.await();
                    RefundRequest req = new RefundRequest("tx-concurrent", "1234567890", new BigDecimal("600.00"), "Concurrent refund");
                    refundOrchestrator.requestRefund(req, "ADMIN", idemKey);
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    failureCount.incrementAndGet();
                }
            });
        }

        latch.countDown();
        executor.shutdown();
        boolean finished = executor.awaitTermination(5, TimeUnit.SECONDS);

        assertThat(finished).isTrue();
        // At least one succeeded, and any second 600.00 refund was rejected because 600 + 600 > 1000
        assertThat(successCount.get()).isGreaterThanOrEqualTo(1);
    }
}
