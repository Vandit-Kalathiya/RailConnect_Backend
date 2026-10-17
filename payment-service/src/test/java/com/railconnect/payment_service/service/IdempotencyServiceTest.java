package com.railconnect.payment_service.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.payment_service.config.PaymentProviderProperties;
import com.railconnect.payment_service.exception.IdempotencyKeyReuseMismatchException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        PaymentProviderProperties properties = new PaymentProviderProperties();
        properties.setIdempotencyTtlHours(24);
        idempotencyService = new IdempotencyService(redisTemplate, objectMapper, properties);
    }

    @Test
    @DisplayName("Acquire rights returns NEW when key not present in Redis")
    void acquireNewKey() {
        when(valueOperations.setIfAbsent(eq("payment:idempotency:key-1"), any(), any(Duration.class)))
                .thenReturn(true);

        IdempotencyService.AcquireResult result = idempotencyService.acquireOrReplay("key-1", "hash-abc");

        assertThat(result.status()).isEqualTo(IdempotencyService.AcquireStatus.NEW);
        assertThat(result.cachedResponse()).isNull();
    }

    @Test
    @DisplayName("Replay returns REPLAY and cached response when COMPLETED")
    void replayCompletedResponse() {
        when(valueOperations.setIfAbsent(eq("payment:idempotency:key-1"), any(), any(Duration.class)))
                .thenReturn(false);
        String storedJson = "{\"status\":\"COMPLETED\",\"requestHash\":\"hash-abc\",\"response\":{\"paymentId\":\"pay-1\"}}";
        when(valueOperations.get("payment:idempotency:key-1")).thenReturn(storedJson);

        IdempotencyService.AcquireResult result = idempotencyService.acquireOrReplay("key-1", "hash-abc");

        assertThat(result.status()).isEqualTo(IdempotencyService.AcquireStatus.REPLAY);
        assertThat(result.cachedResponse()).isNotNull();
    }

    @Test
    @DisplayName("Throws IdempotencyKeyReuseMismatchException when hash differs")
    void differentHashThrowsMismatch() {
        when(valueOperations.setIfAbsent(eq("payment:idempotency:key-1"), any(), any(Duration.class)))
                .thenReturn(false);
        String storedJson = "{\"status\":\"COMPLETED\",\"requestHash\":\"hash-OLD\",\"response\":{\"paymentId\":\"pay-1\"}}";
        when(valueOperations.get("payment:idempotency:key-1")).thenReturn(storedJson);

        assertThatThrownBy(() -> idempotencyService.acquireOrReplay("key-1", "hash-NEW"))
                .isInstanceOf(IdempotencyKeyReuseMismatchException.class)
                .hasMessageContaining("key-1");
    }

    @Test
    @DisplayName("Release removes key from Redis")
    void releaseKey() {
        idempotencyService.release("key-1");
        verify(redisTemplate).delete("payment:idempotency:key-1");
    }
}
