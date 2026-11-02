package com.railconnect.api_gateway.util;

import com.railconnect.common.constant.SecurityConstants;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rotation behaviour at the API gateway: the gateway is the component that validates every
 * inbound token, so it must accept tokens signed by the previous key during the grace period
 * and reject tokens signed by a retired or unknown key.
 */
class JwtRotationGracePeriodTest {

    /** Mirrors JwtUtils.buildKey so a token can be minted with a key the gateway will derive. */
    private static SecretKey keyFor(String secretStr) {
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(secretStr);
            if (keyBytes.length < 64) {
                keyBytes = secretStr.getBytes(StandardCharsets.UTF_8);
            }
        } catch (IllegalArgumentException e) {
            keyBytes = secretStr.getBytes(StandardCharsets.UTF_8);
        }
        if (keyBytes.length < 64) {
            byte[] padded = new byte[64];
            System.arraycopy(keyBytes, 0, padded, 0, keyBytes.length);
            for (int i = keyBytes.length; i < 64; i++) {
                padded[i] = (byte) (i ^ 0x5A);
            }
            keyBytes = padded;
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    private static String tokenSignedWith(String secretStr, String version) {
        Date now = new Date();
        return Jwts.builder()
                .subject("user-1")
                .claim(SecurityConstants.CLAIM_USER_ID, "user-1")
                .claim(SecurityConstants.CLAIM_EMAIL, "u@example.com")
                .claim(SecurityConstants.CLAIM_ROLES, "ROLE_USER")
                .claim(SecurityConstants.CLAIM_MFA_VERIFIED, true)
                .claim(SecurityConstants.CLAIM_SECRET_VERSION, version)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + 900_000L))
                .signWith(keyFor(secretStr), Jwts.SIG.HS512)
                .compact();
    }

    private static JwtUtils gatewayConfiguredWith(String primary, String previous, String version) {
        JwtUtils jwtUtils = new JwtUtils();
        ReflectionTestUtils.setField(jwtUtils, "primarySecretConfig", primary);
        ReflectionTestUtils.setField(jwtUtils, "previousSecretConfig", previous == null ? "" : previous);
        ReflectionTestUtils.setField(jwtUtils, "secretVersion", version);
        ReflectionTestUtils.setField(jwtUtils, "expirationMs", 3_600_000L);
        jwtUtils.init();
        return jwtUtils;
    }

    // Deliberately distinct, non-production test keys.
    private static final String OLD_SECRET =
            "b2xkLWdhdGV3YXktc2VjcmV0LWZvci1yb3RhdGlvbi10ZXN0LW9ubHktMTIzNDU2Nzg5MA==";
    private static final String NEW_SECRET =
            "bmV3LWdhdGV3YXktc2VjcmV0LWZvci1yb3RhdGlvbi10ZXN0LW9ubHktOTg3NjU0MzIxMA==";
    private static final String UNKNOWN_SECRET =
            "dW5rbm93bi1nYXRld2F5LXNlY3JldC1mb3ItdGVzdGluZy1vbmx5LTAwMDAwMDAwMDA=";

    @Test
    void gatewayAcceptsTokenSignedWithTheRetiredKeyDuringGracePeriod() {
        String preRotationToken = tokenSignedWith(OLD_SECRET, "v1");

        JwtUtils afterRotation = gatewayConfiguredWith(NEW_SECRET, OLD_SECRET, "v2");

        assertTrue(afterRotation.validateToken(preRotationToken),
                "gateway must keep accepting tokens signed with the previous key during rotation");
        assertEquals("user-1", afterRotation.extractUserId(preRotationToken));
    }

    @Test
    void gatewayAcceptsTokenSignedWithTheNewKey() {
        JwtUtils afterRotation = gatewayConfiguredWith(NEW_SECRET, OLD_SECRET, "v2");
        String token = afterRotation.generateToken("user-2", "v@example.com", List.of("ROLE_USER"), 900_000L);

        assertTrue(afterRotation.validateToken(token));
        assertNotNull(afterRotation.extractUserId(token));
    }

    @Test
    void gatewayRejectsTokenSignedWithAnUnknownKey() {
        JwtUtils afterRotation = gatewayConfiguredWith(NEW_SECRET, OLD_SECRET, "v2");

        assertFalse(afterRotation.validateToken(tokenSignedWith(UNKNOWN_SECRET, "v2")),
                "a token signed with an unrelated key must never validate");
    }

    @Test
    void gatewayRejectsRetiredKeyOnceGracePeriodEnds() {
        String preRotationToken = tokenSignedWith(OLD_SECRET, "v1");

        JwtUtils afterGrace = gatewayConfiguredWith(NEW_SECRET, null, "v2");

        assertFalse(afterGrace.validateToken(preRotationToken),
                "once previous-secret is cleared the retired key must no longer be trusted");
    }

    @Test
    void claimsExtractedAfterRotationPreserveIdentity() {
        JwtUtils afterRotation = gatewayConfiguredWith(NEW_SECRET, OLD_SECRET, "v2");
        Claims claims = afterRotation.extractAllClaims(tokenSignedWith(OLD_SECRET, "v1"));

        assertEquals("user-1", afterRotation.extractUserId(tokenSignedWith(OLD_SECRET, "v1")));
        assertEquals("u@example.com", afterRotation.extractEmail(tokenSignedWith(OLD_SECRET, "v1")));
        assertEquals("ROLE_USER", afterRotation.extractRoles(tokenSignedWith(OLD_SECRET, "v1")));
        assertNotNull(claims);
    }
}
