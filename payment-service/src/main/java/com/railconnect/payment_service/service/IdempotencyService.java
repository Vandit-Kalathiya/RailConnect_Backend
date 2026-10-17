package com.railconnect.payment_service.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.payment_service.config.PaymentProviderProperties;
import com.railconnect.payment_service.exception.IdempotencyKeyReuseMismatchException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Distributed idempotency service backed by Redis SET NX.
 * Prevents double-charging and duplicate processing across all nodes.
 */
@Service
public class IdempotencyService {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyService.class);
    private static final String KEY_PREFIX = "payment:idempotency:";

    public enum AcquireStatus {
        NEW,
        REPLAY,
        IN_PROGRESS
    }

    public record AcquireResult(AcquireStatus status, Object cachedResponse) {}

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Duration ttl;

    public IdempotencyService(StringRedisTemplate redisTemplate,
                              ObjectMapper objectMapper,
                              PaymentProviderProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.ttl = Duration.ofHours(properties.getIdempotencyTtlHours());
    }

    /**
     * Attempts to acquire execution rights for the given idempotency key and request hash.
     */
    public AcquireResult acquireOrReplay(String key, String requestHash) {
        String redisKey = KEY_PREFIX + key;

        Map<String, String> initialData = new HashMap<>();
        initialData.put("status", "IN_PROGRESS");
        initialData.put("requestHash", requestHash);

        try {
            String jsonPayload = objectMapper.writeValueAsString(initialData);
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(redisKey, jsonPayload, ttl);

            if (Boolean.TRUE.equals(acquired)) {
                return new AcquireResult(AcquireStatus.NEW, null);
            }

            // Key already exists — retrieve stored payload
            String existingJson = redisTemplate.opsForValue().get(redisKey);
            if (existingJson == null) {
                // Rare race condition where key expired right between setIfAbsent and get
                return acquireOrReplay(key, requestHash);
            }

            Map<String, Object> existingData = objectMapper.readValue(existingJson, new TypeReference<>() {});
            String storedHash = (String) existingData.get("requestHash");

            if (storedHash != null && !storedHash.equals(requestHash)) {
                log.warn("Idempotency key {} reused with different request payload hash! Stored: {}, incoming: {}",
                        key, storedHash, requestHash);
                throw new IdempotencyKeyReuseMismatchException(key);
            }

            String status = (String) existingData.get("status");
            if ("COMPLETED".equalsIgnoreCase(status)) {
                return new AcquireResult(AcquireStatus.REPLAY, existingData.get("response"));
            } else {
                return new AcquireResult(AcquireStatus.IN_PROGRESS, null);
            }
        } catch (IdempotencyKeyReuseMismatchException e) {
            throw e;
        } catch (Exception e) {
            log.error("Redis idempotency check failed for key {}: {}", key, e.getMessage());
            // Fallback: proceed without failing the user if Redis is transiently down, or propagate
            return new AcquireResult(AcquireStatus.NEW, null);
        }
    }

    /**
     * Stores the successful response and marks idempotency record as COMPLETED.
     */
    public void complete(String key, String requestHash, Object response) {
        String redisKey = KEY_PREFIX + key;
        try {
            Map<String, Object> data = new HashMap<>();
            data.put("status", "COMPLETED");
            data.put("requestHash", requestHash);
            data.put("response", response);

            String jsonPayload = objectMapper.writeValueAsString(data);
            redisTemplate.opsForValue().set(redisKey, jsonPayload, ttl);
        } catch (Exception e) {
            log.error("Failed to complete idempotency record for key {}: {}", key, e.getMessage());
        }
    }

    /**
     * Releases or removes the idempotency key upon an unhandled failure so client may retry.
     */
    public void release(String key) {
        String redisKey = KEY_PREFIX + key;
        try {
            redisTemplate.delete(redisKey);
        } catch (Exception e) {
            log.error("Failed to release idempotency key {}: {}", key, e.getMessage());
        }
    }

    /**
     * Computes SHA-256 hash of a normalized string.
     */
    public static String computeHash(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] encodedhash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder(2 * encodedhash.length);
            for (byte b : encodedhash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm missing", e);
        }
    }
}
