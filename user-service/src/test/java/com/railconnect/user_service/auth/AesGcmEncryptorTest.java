package com.railconnect.user_service.auth;

import com.railconnect.user_service.security.AesGcmEncryptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AesGcmEncryptorTest {

    private AesGcmEncryptor encryptor;

    @BeforeEach
    void setUp() {
        encryptor = new AesGcmEncryptor("test-secret-encryption-key-for-mfa-2026-secure");
    }

    @Test
    void testEncryptAndDecrypt() {
        String original = "JBSWY3DPEHPK3PXP";
        String encrypted = encryptor.encrypt(original);

        assertNotNull(encrypted);
        assertNotEquals(original, encrypted);

        String decrypted = encryptor.decrypt(encrypted);
        assertEquals(original, decrypted);
    }

    @Test
    void testNullHandling() {
        assertNull(encryptor.encrypt(null));
        assertNull(encryptor.decrypt(null));
    }
}
