package com.railconnect.user_service.security;

import com.railconnect.common.exception.ValidationException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Component
public class PasswordPolicyValidator {

    private static final int MIN_LENGTH = 12;
    private static final int MAX_LENGTH = 128;

    private static final Set<String> COMMON_PASSWORDS = Set.of(
            "password1234!",
            "admin1234567!",
            "railconnect123!",
            "welcome12345!",
            "letmein12345!",
            "changeme1234!",
            "qwertyuiop123!"
    );

    public void validate(String password) {
        if (password == null || password.isBlank()) {
            throw new ValidationException("Password cannot be empty");
        }

        List<String> errors = new ArrayList<>();

        if (password.length() < MIN_LENGTH) {
            errors.add("Password must be at least " + MIN_LENGTH + " characters long");
        }
        if (password.length() > MAX_LENGTH) {
            errors.add("Password must not exceed " + MAX_LENGTH + " characters");
        }
        if (!password.matches(".*[A-Z].*")) {
            errors.add("Password must contain at least one uppercase letter");
        }
        if (!password.matches(".*[a-z].*")) {
            errors.add("Password must contain at least one lowercase letter");
        }
        if (!password.matches(".*\\d.*")) {
            errors.add("Password must contain at least one digit");
        }
        if (!password.matches(".*[!@#$%^&*()_+\\-=\\[\\]{}|;:,.<>?].*")) {
            errors.add("Password must contain at least one special character");
        }

        if (COMMON_PASSWORDS.contains(password.toLowerCase().trim())) {
            errors.add("Password is too common and easily guessable");
        }

        if (!errors.isEmpty()) {
            throw new ValidationException("Password policy violation: " + String.join("; ", errors));
        }
    }
}
