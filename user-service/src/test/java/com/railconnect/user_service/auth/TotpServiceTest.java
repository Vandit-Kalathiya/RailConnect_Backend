package com.railconnect.user_service.auth;

import com.railconnect.user_service.security.TotpService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TotpServiceTest {

    private TotpService totpService;

    @BeforeEach
    void setUp() {
        totpService = new TotpService();
    }

    @Test
    void testGenerateSecretAndVerify() {
        String secret = totpService.generateSecret();
        assertNotNull(secret);
        assertTrue(secret.length() >= 16);

        // A freshly generated secret should verify null/blank safely
        assertFalse(totpService.verifyCode(secret, null));
        assertFalse(totpService.verifyCode(secret, ""));
        assertFalse(totpService.verifyCode(secret, "abcdef"));
    }

    @Test
    void testGetOtpAuthUrl() {
        String url = totpService.getOtpAuthUrl("JBSWY3DPEHPK3PXP", "alice@railconnect.com");
        assertNotNull(url);
        assertTrue(url.startsWith("otpauth://totp/"));
        assertTrue(url.contains("secret=JBSWY3DPEHPK3PXP"));
    }

    @Test
    void testGenerateQrCodeDataUrl() {
        String url = totpService.getOtpAuthUrl("JBSWY3DPEHPK3PXP", "alice@railconnect.com");
        String qr = totpService.generateQrCodeDataUrl(url, 200, 200);
        assertNotNull(qr);
        assertTrue(qr.startsWith("data:image/png;base64,"));
    }
}
