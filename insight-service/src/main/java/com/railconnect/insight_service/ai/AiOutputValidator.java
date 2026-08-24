package com.railconnect.insight_service.ai;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Enforces AI safety validation (section 30): structured LLM output is never trusted blindly.
 * Every {@code .entity(...)} result is bean-validated (delay minutes &gt;= 0, scores in [0,1],
 * risk/demand enums, non-blank text) before it is allowed to reach a business service or API
 * response. Invalid output is treated the same as a provider failure.
 */
@Component
public class AiOutputValidator {

    private final Validator validator;

    public AiOutputValidator(Validator validator) {
        this.validator = validator;
    }

    public <T> T requireValid(T value) {
        if (value == null) {
            throw new AiUnavailableException("AI provider returned an empty structured response.");
        }
        Set<ConstraintViolation<T>> violations = validator.validate(value);
        if (!violations.isEmpty()) {
            String details = violations.stream()
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .collect(Collectors.joining(", "));
            throw new AiUnavailableException("AI provider returned an invalid structured response: " + details);
        }
        return value;
    }
}
