package com.railconnect.notification_service.service;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class NotificationTemplateEngine {

    private static final Logger log = LoggerFactory.getLogger(NotificationTemplateEngine.class);

    @Value("${railconnect.mail.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    @Value("${railconnect.mail.api-gateway-url:http://localhost:4000}")
    private String apiGatewayUrl;

    @Value("classpath:templates/email-verification.st")
    private Resource emailVerificationTemplate;

    @Value("classpath:templates/password-reset.st")
    private Resource passwordResetTemplate;

    @Value("classpath:templates/login-otp.st")
    private Resource loginOtpTemplate;

    @Value("classpath:templates/booking-confirmation.st")
    private Resource bookingConfirmationTemplate;

    @Value("classpath:templates/payment-receipt.st")
    private Resource paymentReceiptTemplate;

    @Value("classpath:templates/booking-cancelled.st")
    private Resource bookingCancelledTemplate;

    @Value("classpath:templates/generic-notification.st")
    private Resource genericNotificationTemplate;

    private final Map<String, String> templateCache = new ConcurrentHashMap<>();

    @PostConstruct
    public void initTemplates() {
        cacheTemplate("EMAIL_VERIFICATION", emailVerificationTemplate);
        cacheTemplate("USER_REGISTERED", emailVerificationTemplate);
        cacheTemplate("PASSWORD_RESET", passwordResetTemplate);
        cacheTemplate("PASSWORD_RESET_REQUESTED", passwordResetTemplate);
        cacheTemplate("USER_PASSWORD_RESET_REQUESTED", passwordResetTemplate);
        cacheTemplate("LOGIN_OTP", loginOtpTemplate);
        cacheTemplate("OTP_REQUESTED", loginOtpTemplate);
        cacheTemplate("USER_OTP_REQUESTED", loginOtpTemplate);
        cacheTemplate("BOOKING_CONFIRMATION", bookingConfirmationTemplate);
        cacheTemplate("BOOKING_CREATED", bookingConfirmationTemplate);
        cacheTemplate("PAYMENT_RECEIPT", paymentReceiptTemplate);
        cacheTemplate("PAYMENT_COMPLETED", paymentReceiptTemplate);
        cacheTemplate("BOOKING_CANCELLED", bookingCancelledTemplate);
        cacheTemplate("GENERIC", genericNotificationTemplate);
        log.info(">> [NOTIFICATION TEMPLATES] Successfully loaded and cached {} email templates as Resource data types.", templateCache.size());
    }

    private void cacheTemplate(String key, Resource resource) {
        if (resource == null) {
            log.warn("Template resource for '{}' is null", key);
            return;
        }
        try (InputStream is = resource.getInputStream()) {
            String content = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            templateCache.put(key, content);
        } catch (IOException e) {
            log.error("Failed to load template resource '{}' from {}: {}", key, resource.getFilename(), e.getMessage(), e);
        }
    }

    public String render(String templateName, Map<String, Object> params) {
        if (params == null) {
            params = new HashMap<>();
        } else {
            params = new HashMap<>(params);
        }

        String templateKey = templateName != null ? templateName.toUpperCase() : "GENERIC";
        String templateContent = templateCache.getOrDefault(templateKey, templateCache.get("GENERIC"));

        if (templateContent == null) {
            log.warn("Template '{}' not found in cache. Falling back to default generation.", templateName);
            return renderFallback(templateName, params);
        }

        // Enrich standard derived parameters
        enrichParameters(templateKey, params);

        return processPlaceholders(templateContent, params);
    }

    private void enrichParameters(String templateKey, Map<String, Object> params) {
        params.putIfAbsent("name", params.getOrDefault("fullName", "RailConnect Traveler"));

        if ("EMAIL_VERIFICATION".equals(templateKey) || "USER_REGISTERED".equals(templateKey)) {
            String token = String.valueOf(params.getOrDefault("verificationToken", params.getOrDefault("token", "")));
            String verifyUrl = apiGatewayUrl + "/api/v1/auth/verify-email?token=" + token;
            params.putIfAbsent("verifyUrl", verifyUrl);
        } else if (templateKey.contains("PASSWORD_RESET")) {
            String token = String.valueOf(params.getOrDefault("resetToken", params.getOrDefault("token", "")));
            String resetUrl = frontendUrl + "/reset-password?token=" + token;
            params.putIfAbsent("resetUrl", resetUrl);
        } else if (templateKey.contains("OTP")) {
            params.putIfAbsent("otp", params.getOrDefault("otpCode", "------"));
        } else if (templateKey.contains("BOOKING") && !templateKey.contains("CANCELLED")) {
            params.putIfAbsent("pnr", "N/A");
            params.putIfAbsent("trainNumber", "N/A");
            params.putIfAbsent("totalFare", "0.00");
        } else if (templateKey.contains("PAYMENT")) {
            params.putIfAbsent("amount", "0.00");
            params.putIfAbsent("pnr", "N/A");
            params.putIfAbsent("paymentGateway", "RailConnect Pay");
            params.putIfAbsent("paymentId", "N/A");
        } else if (templateKey.contains("CANCELLED")) {
            params.putIfAbsent("pnr", "N/A");
            params.putIfAbsent("refundAmount", "0.00");
        } else {
            params.putIfAbsent("subject", "RailConnect Alert");
            params.putIfAbsent("title", "RailConnect Notification");
            params.putIfAbsent("message", "You have a new update on your RailConnect account.");
        }
    }

    private String processPlaceholders(String template, Map<String, Object> params) {
        String result = template;
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            String placeholder = "{{" + entry.getKey() + "}}";
            String altPlaceholder = "${" + entry.getKey() + "}";
            String value = entry.getValue() != null ? String.valueOf(entry.getValue()) : "";
            result = result.replace(placeholder, value).replace(altPlaceholder, value);
        }
        return result;
    }

    private String renderFallback(String templateName, Map<String, Object> params) {
        StringBuilder sb = new StringBuilder();
        sb.append("<p>Notification for event: <strong>").append(escape(templateName)).append("</strong></p><ul>");
        params.forEach((k, v) -> sb.append("<li><strong>").append(escape(k)).append(":</strong> ").append(escape(String.valueOf(v))).append("</li>"));
        sb.append("</ul>");
        return sb.toString();
    }

    private String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}

