package com.railconnect.notification_service.security;

import com.railconnect.common.constant.SecurityConstants;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class JwtTokenValidator {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenValidator.class);
    private static final int MIN_KEY_BYTES = 64; // 512 bits for HS512

    @Value("${railconnect.jwt.secret:UkFJTF9DT05ORUNUX1NFQ1VSRV9IUzUxMl9TSEFSRURfU0lHTklOR19LRVlfRk9SX0FVVEhFTlRJQ0FUSU9OX0FORF9BVVRIT1JJWkFUSU9OXzIwMjY=}")
    private String primarySecretConfig;

    @Value("${railconnect.jwt.previous-secret:}")
    private String previousSecretConfig;

    @Value("${railconnect.jwt.secret-version:v1}")
    private String secretVersion;

    private SecretKey primaryKey;
    private final Map<String, SecretKey> acceptedKeys = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        this.primaryKey = buildKey(primarySecretConfig);
        acceptedKeys.put(secretVersion, primaryKey);

        if (previousSecretConfig != null && !previousSecretConfig.isBlank()) {
            SecretKey prevKey = buildKey(previousSecretConfig);
            acceptedKeys.put("prev", prevKey);
        }

        log.info("WebSocket JWT Token Validator initialized with HS512 (primary version={})", secretVersion);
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

    public Claims extractAllClaims(String token) {
        Exception lastException = null;

        for (Map.Entry<String, SecretKey> entry : acceptedKeys.entrySet()) {
            try {
                return Jwts.parser()
                        .verifyWith(entry.getValue())
                        .build()
                        .parseSignedClaims(token)
                        .getPayload();
            } catch (Exception ex) {
                lastException = ex;
            }
        }

        if (lastException instanceof JwtException) {
            throw (JwtException) lastException;
        }
        throw new JwtException("Failed to validate JWT token for WebSocket with configured secrets", lastException);
    }

    public boolean validateToken(String token) {
        try {
            Claims claims = extractAllClaims(token);
            return claims.getExpiration() == null || !claims.getExpiration().before(new Date());
        } catch (JwtException | IllegalArgumentException ex) {
            log.warn("Invalid JWT token provided in WebSocket handshake: {}", ex.getMessage());
            return false;
        }
    }

    public StompPrincipal extractPrincipal(String token) {
        Claims claims = extractAllClaims(token);
        String userId = claims.get(SecurityConstants.CLAIM_USER_ID, String.class);
        if (userId == null || userId.isBlank()) {
            userId = claims.getSubject();
        }
        String email = claims.get(SecurityConstants.CLAIM_EMAIL, String.class);
        String rolesStr = claims.get(SecurityConstants.CLAIM_ROLES, String.class);
        List<String> roles = List.of();
        if (rolesStr != null && !rolesStr.isBlank()) {
            roles = Arrays.stream(rolesStr.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
        }
        return new StompPrincipal(userId, email, roles);
    }
}
