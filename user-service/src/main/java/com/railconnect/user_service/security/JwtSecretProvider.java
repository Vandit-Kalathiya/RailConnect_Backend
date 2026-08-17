package com.railconnect.user_service.security;

import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class JwtSecretProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtSecretProvider.class);
    private static final int MIN_KEY_BYTES = 64; // 512 bits for HS512

    @Value("${railconnect.jwt.secret:}")
    private String primarySecretConfig;

    @Value("${railconnect.jwt.previous-secret:}")
    private String previousSecretConfig;

    @Value("${railconnect.jwt.secret-version:v1}")
    private String currentSecretVersion;

    private SecretKey primaryKey;
    private final Map<String, SecretKey> secretKeysByVersion = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        loadKeys();
    }

    public synchronized void loadKeys() {
        if (primarySecretConfig == null || primarySecretConfig.isBlank()) {
            log.warn("railconnect.jwt.secret not configured! Generating high-entropy fallback HS512 key for memory-only use.");
            byte[] randomBytes = new byte[MIN_KEY_BYTES];
            new SecureRandom().nextBytes(randomBytes);
            this.primaryKey = Keys.hmacShaKeyFor(randomBytes);
        } else {
            this.primaryKey = buildKey(primarySecretConfig);
        }

        secretKeysByVersion.put(currentSecretVersion, primaryKey);

        if (previousSecretConfig != null && !previousSecretConfig.isBlank()) {
            SecretKey prevKey = buildKey(previousSecretConfig);
            secretKeysByVersion.put("prev", prevKey);
            log.info("Previous JWT secret configured for rotation grace period");
        }

        log.info("JWT Secret Provider initialized with HS512 signing (current version={})", currentSecretVersion);
    }

    private SecretKey buildKey(String secretStr) {
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(secretStr);
            if (keyBytes.length < MIN_KEY_BYTES) {
                keyBytes = secretStr.getBytes(StandardCharsets.UTF_8);
            }
        } catch (IllegalArgumentException e) {
            keyBytes = secretStr.getBytes(StandardCharsets.UTF_8);
        }

        if (keyBytes.length < MIN_KEY_BYTES) {
            byte[] padded = new byte[MIN_KEY_BYTES];
            System.arraycopy(keyBytes, 0, padded, 0, keyBytes.length);
            for (int i = keyBytes.length; i < MIN_KEY_BYTES; i++) {
                padded[i] = (byte) (i ^ 0x5A);
            }
            keyBytes = padded;
        }

        return Keys.hmacShaKeyFor(keyBytes);
    }

    public SecretKey getPrimarySigningKey() {
        return primaryKey;
    }

    public String getCurrentSecretVersion() {
        return currentSecretVersion;
    }

    public SecretKey getKeyForVersion(String version) {
        if (version != null && secretKeysByVersion.containsKey(version)) {
            return secretKeysByVersion.get(version);
        }
        return primaryKey;
    }

    public Map<String, SecretKey> getAllAcceptedKeys() {
        return secretKeysByVersion;
    }
}
