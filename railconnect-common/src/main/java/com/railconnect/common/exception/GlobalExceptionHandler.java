package com.railconnect.common.exception;

import com.railconnect.common.context.CorrelationContext;
import com.railconnect.common.dto.ApiError;
import com.railconnect.common.dto.ApiResponse;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleResourceNotFound(ResourceNotFoundException ex) {
        log.warn("Resource not found: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.error(ex.getCode() != null ? ex.getCode() : "RESOURCE_NOT_FOUND", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ApiResponse<Void>> handleDuplicateResource(DuplicateResourceException ex) {
        log.warn("Duplicate resource: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error(ex.getCode() != null ? ex.getCode() : "DUPLICATE_RESOURCE", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(SeatUnavailableException.class)
    public ResponseEntity<ApiResponse<Void>> handleSeatUnavailable(SeatUnavailableException ex) {
        log.warn("Seat unavailable: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error(ex.getCode() != null ? ex.getCode() : "SEAT_UNAVAILABLE", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(HoldExpiredException.class)
    public ResponseEntity<ApiResponse<Void>> handleHoldExpired(HoldExpiredException ex) {
        log.warn("Hold expired: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.GONE)
                .body(ApiResponse.error(ex.getCode() != null ? ex.getCode() : "HOLD_EXPIRED", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnauthorized(UnauthorizedException ex) {
        log.warn("Unauthorized access: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.error(ex.getCode() != null ? ex.getCode() : "UNAUTHORIZED", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiResponse<Void>> handleForbidden(ForbiddenException ex) {
        log.warn("Forbidden access: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.error(ex.getCode() != null ? ex.getCode() : "FORBIDDEN", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessRule(BusinessRuleException ex) {
        log.warn("Business rule violation: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(ApiResponse.error(ex.getCode() != null ? ex.getCode() : "BUSINESS_RULE_VIOLATION", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ApiResponse<Void>> handleCustomValidation(ValidationException ex) {
        log.warn("Validation error: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error(ex.getCode() != null ? ex.getCode() : "VALIDATION_ERROR", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(BookingException.class)
    public ResponseEntity<ApiResponse<Void>> handleBookingException(BookingException ex) {
        log.warn("Booking error: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error(ex.getCode() != null ? ex.getCode() : "BOOKING_ERROR", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(PaymentException.class)
    public ResponseEntity<ApiResponse<Void>> handlePaymentException(PaymentException ex) {
        log.warn("Payment error: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED)
                .body(ApiResponse.error(ex.getCode() != null ? ex.getCode() : "PAYMENT_ERROR", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(BaseException.class)
    public ResponseEntity<ApiResponse<Void>> handleBaseException(BaseException ex) {
        String msg = ex.getMessage() != null ? ex.getMessage() : "Domain error";
        String lower = msg.toLowerCase();
        HttpStatus status = HttpStatus.BAD_REQUEST;
        if (lower.contains("not found")) {
            status = HttpStatus.NOT_FOUND;
        } else if (lower.contains("conflict") || lower.contains("already exists")) {
            status = HttpStatus.CONFLICT;
        } else if (lower.contains("forbidden") || lower.contains("access denied")) {
            status = HttpStatus.FORBIDDEN;
        } else if (lower.contains("unauthorized")) {
            status = HttpStatus.UNAUTHORIZED;
        }

        log.warn("Domain exception [code={}, status={}]: {}", ex.getCode(), status, msg);
        return ResponseEntity.status(status)
                .body(ApiResponse.error(ex.getCode() != null ? ex.getCode() : status.name(), msg, CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("Illegal argument: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error("INVALID_ARGUMENT", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalState(IllegalStateException ex) {
        log.warn("Illegal state: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.error("ILLEGAL_STATE", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiResponse<Void>> handleResponseStatus(ResponseStatusException ex) {
        log.warn("Response status exception: {}", ex.getReason());
        String message = ex.getReason() != null ? ex.getReason() : ex.getMessage();
        return ResponseEntity.status(ex.getStatusCode())
                .body(ApiResponse.error(ex.getStatusCode().toString(), message, CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidationException(MethodArgumentNotValidException ex) {
        List<ApiError.ValidationError> validationErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(this::mapFieldError)
                .collect(Collectors.toList());

        String summaryMessage = validationErrors.stream()
                .map(e -> e.getField() + ": " + e.getMessage())
                .collect(Collectors.joining(", "));
        if (summaryMessage.isBlank()) {
            summaryMessage = "Request validation failed";
        }

        ApiError error = new ApiError("VALIDATION_ERROR", summaryMessage, validationErrors);
        ApiResponse<Void> response = new ApiResponse<>(
                false,
                summaryMessage,
                null,
                error,
                Instant.now(),
                CorrelationContext.getCorrelationId()
        );

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error("VALIDATION_ERROR", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleHttpMessageNotReadable(HttpMessageNotReadableException ex) {
        log.warn("Malformed HTTP request body: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error("MALFORMED_REQUEST_BODY", "Required request body is missing or malformed", CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParameter(MissingServletRequestParameterException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error("MISSING_PARAMETER", "Missing required request parameter: " + ex.getParameterName(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error("TYPE_MISMATCH", "Invalid parameter value for: " + ex.getName(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(ApiResponse.error("METHOD_NOT_ALLOWED", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(ApiResponse.error("UNSUPPORTED_MEDIA_TYPE", ex.getMessage(), CorrelationContext.getCorrelationId()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGenericException(Exception ex) {
        String msg = ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage()
                : "An unexpected error occurred. Please contact support.";
        String lower = msg.toLowerCase();

        HttpStatus status = HttpStatus.BAD_REQUEST;
        String code = "APPLICATION_ERROR";

        if (lower.contains("not found")) {
            status = HttpStatus.NOT_FOUND;
            code = "RESOURCE_NOT_FOUND";
            log.warn("Not found exception [correlationId={}]: {}", CorrelationContext.getCorrelationId(), msg);
        } else if (lower.contains("forbidden") || lower.contains("access denied")) {
            status = HttpStatus.FORBIDDEN;
            code = "FORBIDDEN";
            log.warn("Access denied exception [correlationId={}]: {}", CorrelationContext.getCorrelationId(), msg);
        } else if (lower.contains("unauthorized")) {
            status = HttpStatus.UNAUTHORIZED;
            code = "UNAUTHORIZED";
            log.warn("Unauthorized exception [correlationId={}]: {}", CorrelationContext.getCorrelationId(), msg);
        } else if (lower.contains("conflict") || lower.contains("already exists")) {
            status = HttpStatus.CONFLICT;
            code = "CONFLICT";
            log.warn("Conflict exception [correlationId={}]: {}", CorrelationContext.getCorrelationId(), msg);
        } else {
            log.error("Unhandled error [correlationId={}]: ", CorrelationContext.getCorrelationId(), ex);
        }

        return ResponseEntity.status(status)
                .body(ApiResponse.error(code, msg, CorrelationContext.getCorrelationId()));
    }

    private ApiError.ValidationError mapFieldError(FieldError fieldError) {
        return new ApiError.ValidationError(fieldError.getField(), fieldError.getDefaultMessage());
    }
}
