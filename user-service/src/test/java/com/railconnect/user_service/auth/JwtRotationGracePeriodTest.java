package com.railconnect.user_service.auth;

import com.railconnect.user_service.security.JwtSecretProvider;
import com.railconnect.user_service.security.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Proves the JWT rotation grace period works end to end: a token signed with the OLD key must
 * still validate while that key is configured as previous-secret, and a token signed with the
 * NEW key must validate too. Without this, a rotation would log every active user out.
 */
class JwtRotationGracePeriodTest {

    private static final String OLD_SECRET =
            "b2xkLXNlY3JldC1mb3Itcm90YXRpb24tdGVzdC1vbmx5LXZhbHVlLTEyMzQ1Njc4OTA=";
    private static final String NEW_SECRET =
            "bmV3LXNlY3JldC1mb3Itcm90YXRpb24tdGVzdC1vbmx5LXZhbHVlLTk4NzY1NDMyMTA=";

    private JwtTokenProvider providerFor(String primary, String previous, String version) {
        JwtSecretProvider secrets = new JwtSecretProvider();
        ReflectionTestUtils.setField(secrets, "primarySecretConfig", primary);
        ReflectionTestUtils.setField(secrets, "previousSecretConfig", previous == null ? "" : previous);
        ReflectionTestUtils.setField(secrets, "currentSecretVersion", version);
        secrets.init();

        JwtTokenProvider provider = new JwtTokenProvider(secrets);
        ReflectionTestUtils.setField(provider, "accessTokenTtlMs", 900000L);
        ReflectionTestUtils.setField(provider, "issuer", "railconnect-user-service");
        return provider;
    }

    @Test
    void tokenSignedBeforeRotationStillValidatesDuringGracePeriod() {
        // "Before rotation": old secret is primary.
        String tokenFromBeforeRotation = providerFor(OLD_SECRET, "", "v1")
                .generateAccessToken("user-1", "u@example.com", java.util.List.of("ROLE_USER"), true, false, false);

        // "After rotation": new secret is primary, old secret retained for grace.
        JwtTokenProvider afterRotation = providerFor(NEW_SECRET, OLD_SECRET, "v2");

        assertTrue(afterRotation.validateToken(tokenFromBeforeRotation),
                "A token issued before rotation must remain valid during the grace period");
        Claims claims = afterRotation.extractClaims(tokenFromBeforeRotation);
        assertEquals("user-1", claims.get("userId", String.class));
    }

    @Test
    void tokenSignedAfterRotationValidatesAndCarriesNewVersion() {
        JwtTokenProvider afterRotation = providerFor(NEW_SECRET, OLD_SECRET, "v2");

        String token = afterRotation.generateAccessToken("user-2", "v@example.com", java.util.List.of("ROLE_USER"), true, false, false);

        assertTrue(afterRotation.validateToken(token));
        assertEquals("v2", afterRotation.extractClaims(token).get("secretVersion", String.class));
    }

    @Test
    void tokenSignedWithAnUnknownKeyIsRejected() {
        String foreignToken = providerFor(
                "ZW50aXJlbHktdW5yZWxhdGVkLXNlY3JldC12YWx1ZS1mb3ItdGVzdGluZy0wMDAwMDA=",
                "", "v1").generateAccessToken("attacker", "a@example.com", java.util.List.of("ROLE_ADMIN"), true, false, false);

        JwtTokenProvider afterRotation = providerFor(NEW_SECRET, OLD_SECRET, "v2");

        assertTrue(!afterRotation.validateToken(foreignToken),
                "A token signed with an unknown key must not validate after rotation");
    }

    @Test
    void oncePreviousSecretIsRemovedOldTokensStopValidating() {
        String oldToken = providerFor(OLD_SECRET, "", "v1")
                .generateAccessToken("user-1", "u@example.com", java.util.List.of("ROLE_USER"), true, false, false);

        // Grace period over: previous-secret cleared.
        JwtTokenProvider afterGrace = providerFor(NEW_SECRET, null, "v2");

        assertTrue(!afterGrace.validateToken(oldToken),
                "After the grace period ends, tokens signed with the retired key must be rejected");
    }
}
