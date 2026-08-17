package com.railconnect.user_service.auth;

import com.railconnect.user_service.security.TotpService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class TotpServiceTest {

    private TotpService totpService;

    @BeforeEach
    void setUp() {
        totpService = new TotpService();
        ReflectionTestUtils.setField(totpService, "issuer", "RailConnect");
    }

    @Test
    void testSecretGeneration() {
        String secret = totpService.generateSecret();
        assertNotNull(secret);
        assertTrue(secret.length() >= 16);
    }

    @Test
    void testOtpAuthUrlGeneration() {
        String secret = "JBSWY3DPEHPK3PXP";
        String url = totpService.getOtpAuthUrl(secret, "user@railconnect.com");
        assertNotNull(url);
        assertTrue(url.startsWith("otpauth://totp/"));
        assertTrue(url.contains("secret=" + secret));
        assertTrue(url.contains("RailConnect"));
    }

    @Test
    void testVerifyInvalidCode() {
        String secret = totpService.generateSecret();
        assertFalse(totpService.verifyCode(secret, "000000"));
        assertFalse(totpService.verifyCode(secret, "invalid"));
        assertFalse(totpService.verifyCode(null, "123456"));
    }
}
