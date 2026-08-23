package com.railconnect.user_service.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.user_service.auth.dto.MfaConfirmRequest;
import com.railconnect.user_service.auth.dto.MfaVerifyRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class MfaDtoTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void testMfaConfirmRequestWithCodeField() throws Exception {
        String json = "{\"code\": \"443190\"}";
        MfaConfirmRequest request = objectMapper.readValue(json, MfaConfirmRequest.class);

        assertNotNull(request);
        assertEquals("443190", request.getTotpCode());
        assertTrue(validator.validate(request).isEmpty(), "Validation should succeed for code field");
    }

    @Test
    void testMfaConfirmRequestWithTotpCodeField() throws Exception {
        String json = "{\"totpCode\": \"443190\"}";
        MfaConfirmRequest request = objectMapper.readValue(json, MfaConfirmRequest.class);

        assertNotNull(request);
        assertEquals("443190", request.getTotpCode());
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void testMfaVerifyRequestWithCodeAndSessionToken() throws Exception {
        String json = "{\"sessionToken\": \"tok_123\", \"code\": \"443190\"}";
        MfaVerifyRequest request = objectMapper.readValue(json, MfaVerifyRequest.class);

        assertNotNull(request);
        assertEquals("tok_123", request.getMfaSessionToken());
        assertEquals("443190", request.getCode());
        assertTrue(validator.validate(request).isEmpty());
    }
}
