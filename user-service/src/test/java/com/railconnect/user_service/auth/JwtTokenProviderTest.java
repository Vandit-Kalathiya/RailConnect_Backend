package com.railconnect.user_service.auth;

import com.railconnect.user_service.security.JwtSecretProvider;
import com.railconnect.user_service.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenProviderTest {

    private JwtSecretProvider secretProvider;
    private JwtTokenProvider tokenProvider;

    @BeforeEach
    void setUp() {
        secretProvider = new JwtSecretProvider();
        ReflectionTestUtils.setField(secretProvider, "primarySecretConfig",
                "UkFJTF9DT05ORUNUX1NFQ1VSRV9IUzUxMl9TSEFSRURfU0lHTklOR19LRVlfRk9SX0FVVEhFTlRJQ0FUSU9OX0FORF9BVVRIT1JJWkFUSU9OXzIwMjY=");
        ReflectionTestUtils.setField(secretProvider, "currentSecretVersion", "v1");
        secretProvider.init();

        tokenProvider = new JwtTokenProvider(secretProvider);
        ReflectionTestUtils.setField(tokenProvider, "accessTokenTtlMs", 900000L);
        ReflectionTestUtils.setField(tokenProvider, "issuer", "railconnect-user-service");
    }

    @Test
    void testGenerateAndValidateToken() {
        String token = tokenProvider.generateAccessToken(
                "user-123",
                "alice@railconnect.com",
                List.of("ROLE_USER"),
                true,
                false,
                true
        );

        assertNotNull(token);
        assertTrue(tokenProvider.validateToken(token));
        assertEquals("user-123", tokenProvider.extractUserId(token));
        assertEquals("alice@railconnect.com", tokenProvider.extractEmail(token));
        assertEquals("ROLE_USER", tokenProvider.extractRoles(token));
        assertTrue(tokenProvider.extractMfaVerified(token));
    }
}
