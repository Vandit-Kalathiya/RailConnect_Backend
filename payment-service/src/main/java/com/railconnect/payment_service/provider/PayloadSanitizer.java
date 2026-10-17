package com.railconnect.payment_service.provider;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Utility for sanitizing sensitive fields from raw provider payloads
 * before persisting to logs or databases (PCI-DSS compliance).
 */
@Component
public class PayloadSanitizer {

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "cvv", "cvc", "card_number", "number", "pan", "secret", "apikey",
            "authorization", "password", "token", "vpa", "ifsc", "account_number",
            "client_secret", "signature", "key", "api_key"
    );

    private static final String REDACTED = "[REDACTED]";
    private static final Pattern CARD_NUMBER_PATTERN = Pattern.compile("\\b(?:\\d[ -]*?){13,19}\\b");

    private final ObjectMapper objectMapper;

    public PayloadSanitizer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Sanitizes a map by recursively replacing sensitive key values with [REDACTED].
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> sanitize(Map<String, Object> payload) {
        if (payload == null) {
            return Collections.emptyMap();
        }
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : payload.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if (isSensitiveKey(key)) {
                copy.put(key, REDACTED);
            } else if (value instanceof Map<?, ?>) {
                copy.put(key, sanitize((Map<String, Object>) value));
            } else if (value instanceof List<?> list) {
                copy.put(key, sanitizeList(list));
            } else if (value instanceof String str) {
                copy.put(key, maskStringPatterns(str));
            } else {
                copy.put(key, value);
            }
        }
        return copy;
    }

    @SuppressWarnings("unchecked")
    private List<Object> sanitizeList(List<?> list) {
        List<Object> sanitizedList = new ArrayList<>(list.size());
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) {
                sanitizedList.add(sanitize((Map<String, Object>) map));
            } else if (item instanceof List<?> nestedList) {
                sanitizedList.add(sanitizeList(nestedList));
            } else if (item instanceof String str) {
                sanitizedList.add(maskStringPatterns(str));
            } else {
                sanitizedList.add(item);
            }
        }
        return sanitizedList;
    }

    /**
     * Sanitizes a JSON string payload.
     */
    public String sanitizeJsonString(String json) {
        if (json == null || json.isBlank()) {
            return json;
        }
        try {
            Map<String, Object> map = objectMapper.readValue(json, new TypeReference<>() {});
            return objectMapper.writeValueAsString(sanitize(map));
        } catch (Exception e) {
            // If not JSON, apply pattern masking
            return maskStringPatterns(json);
        }
    }

    private boolean isSensitiveKey(String key) {
        if (key == null) return false;
        String normalized = key.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "");
        return SENSITIVE_KEYS.contains(normalized);
    }

    private String maskStringPatterns(String input) {
        if (input == null) return null;
        return CARD_NUMBER_PATTERN.matcher(input).replaceAll("****-****-****-****");
    }
}
