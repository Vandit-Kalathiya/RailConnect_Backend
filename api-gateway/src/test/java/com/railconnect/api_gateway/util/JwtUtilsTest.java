package com.railconnect.api_gateway.util;

import com.railconnect.common.constant.SecurityConstants;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.util.Base64;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilsTest {

    /** Test-only keys. Structurally valid base64 (>=64 bytes for HS512) but intentionally fake. */
    private static final String PRIMARY_SECRET = "UkFJTENPTk5FQ1RfVEVTVF9PTkxZX0dBVEVXQVlfSldUVVRJTFNfUFJJTUFSWV9ET19OT1RfVVNFX0lOX1BST0RVQ1RJT05fX19fX19fX19fX19fX19fX19fXw==";
    private static final String PREVIOUS_SECRET = "UkFJTENPTk5FQ1RfVEVTVF9PTkxZX0dBVEVXQVlfSldUVVRJTFNfUFJFVklPVVNfRE9fTk9UX1VTRV9JTl9QUk9EVUNUSU9OX19fX19fX19fX19fX19fX19fX18=";

    private JwtUtils jwtUtils;

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils();
        ReflectionTestUtils.setField(jwtUtils, "primarySecretConfig", PRIMARY_SECRET);
        ReflectionTestUtils.setField(jwtUtils, "previousSecretConfig", PREVIOUS_SECRET);
        ReflectionTestUtils.setField(jwtUtils, "secretVersion", "v1");
        jwtUtils.init();
    }

    @Test
    void testValidateHs512TokenFromUserService() {
        byte[] keyBytes = Base64.getDecoder().decode(PRIMARY_SECRET);
        SecretKey key = Keys.hmacShaKeyFor(keyBytes);

        String token = Jwts.builder()
                .subject("user-123")
                .claim(SecurityConstants.CLAIM_USER_ID, "user-123")
                .claim(SecurityConstants.CLAIM_EMAIL, "user@railconnect.com")
                .claim(SecurityConstants.CLAIM_ROLES, "ROLE_USER,ROLE_ADMIN")
                .claim(SecurityConstants.CLAIM_MFA_VERIFIED, true)
                .claim(SecurityConstants.CLAIM_SECRET_VERSION, "v1")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 900000))
                .signWith(key, Jwts.SIG.HS512)
                .compact();

        assertTrue(jwtUtils.validateToken(token));
        assertEquals("user-123", jwtUtils.extractUserId(token));
        assertEquals("user@railconnect.com", jwtUtils.extractEmail(token));
        assertEquals("ROLE_USER,ROLE_ADMIN", jwtUtils.extractRoles(token));
        assertTrue(jwtUtils.extractMfaVerified(token));
    }

    @Test
    void testValidatePreviousSecretDuringRotation() {
        byte[] keyBytes = Base64.getDecoder().decode(PREVIOUS_SECRET);
        SecretKey prevKey = Keys.hmacShaKeyFor(keyBytes);

        String token = Jwts.builder()
                .subject("user-legacy")
                .claim(SecurityConstants.CLAIM_USER_ID, "user-legacy")
                .claim(SecurityConstants.CLAIM_EMAIL, "legacy@railconnect.com")
                .claim(SecurityConstants.CLAIM_ROLES, "ROLE_USER")
                .claim(SecurityConstants.CLAIM_MFA_VERIFIED, false)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 900000))
                .signWith(prevKey, Jwts.SIG.HS512)
                .compact();

        assertTrue(jwtUtils.validateToken(token));
        assertEquals("user-legacy", jwtUtils.extractUserId(token));
        assertFalse(jwtUtils.extractMfaVerified(token));
    }

    @Test
    void testInvalidToken() {
        assertFalse(jwtUtils.validateToken("invalid.jwt.token"));
    }
}
