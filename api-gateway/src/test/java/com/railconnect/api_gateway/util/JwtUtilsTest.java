package com.railconnect.api_gateway.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilsTest {

    private JwtUtils jwtUtils;

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils("my-test-super-secret-key-that-is-at-least-256-bits-long!", 3600000);
    }

    @Test
    void testGenerateAndValidateToken() {
        String token = jwtUtils.generateToken("user-123", "user@railconnect.com", List.of("ROLE_USER"));
        assertNotNull(token);
        assertTrue(jwtUtils.validateToken(token));
        assertEquals("user-123", jwtUtils.extractUserId(token));
        assertEquals("user@railconnect.com", jwtUtils.extractEmail(token));
        assertEquals("ROLE_USER", jwtUtils.extractRoles(token));
    }

    @Test
    void testInvalidToken() {
        assertFalse(jwtUtils.validateToken("invalid.jwt.token"));
    }
}
