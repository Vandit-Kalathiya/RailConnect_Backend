package com.railconnect.user_service.auth;

import com.railconnect.common.exception.ValidationException;
import com.railconnect.user_service.security.PasswordPolicyValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordPolicyValidatorTest {

    private PasswordPolicyValidator validator;

    @BeforeEach
    void setUp() {
        validator = new PasswordPolicyValidator();
    }

    @Test
    void testValidPassword() {
        assertDoesNotThrow(() -> validator.validate("StrongPass#2026_Rail"));
    }

    @Test
    void testTooShortPasswordThrows() {
        assertThrows(ValidationException.class, () -> validator.validate("Short1!"));
    }

    @Test
    void testMissingSpecialCharThrows() {
        assertThrows(ValidationException.class, () -> validator.validate("NoSpecialChar12345"));
    }

    @Test
    void testCommonPasswordThrows() {
        assertThrows(ValidationException.class, () -> validator.validate("password1234!"));
    }
}
