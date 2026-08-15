package com.railconnect.common.dto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ApiResponseTest {

    @Test
    void testSuccessResponseCreation() {
        String data = "payload";
        ApiResponse<String> response = ApiResponse.success(data, "Operation succeeded", "corr-123");

        assertTrue(response.isSuccess());
        assertEquals("payload", response.getData());
        assertEquals("Operation succeeded", response.getMessage());
        assertEquals("corr-123", response.getCorrelationId());
        assertNotNull(response.getTimestamp());
        assertNull(response.getError());
    }

    @Test
    void testErrorResponseCreation() {
        ApiResponse<Void> response = ApiResponse.error("RESOURCE_NOT_FOUND", "User not found", "corr-456");

        assertFalse(response.isSuccess());
        assertNull(response.getData());
        assertNotNull(response.getError());
        assertEquals("RESOURCE_NOT_FOUND", response.getError().getCode());
        assertEquals("User not found", response.getError().getMessage());
        assertEquals("corr-456", response.getCorrelationId());
    }
}
