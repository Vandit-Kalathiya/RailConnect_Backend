package com.railconnect.payment_service.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Strongly-typed configuration for every payment provider adapter.
 *
 * <p>Every value binds from {@code railconnect.payment.*}, which resolves from environment
 * variables (see {@code application.yml}). Defaults are deliberately inert placeholders so a
 * service started without credentials fails loudly at the provider call site rather than
 * silently treating an unverifiable payment as successful.
 */
@Configuration
@ConfigurationProperties(prefix = "railconnect.payment")
public class PaymentProviderProperties {

    private RazorpayConfig razorpay = new RazorpayConfig();
    private CashfreeConfig cashfree = new CashfreeConfig();
    private long idempotencyTtlHours = 24;
    /**
     * Minutes a customer has to complete a payment. This is the product-mandated 5-minute window:
     * it drives both the sweeper that expires abandoned transactions and the countdown the client
     * displays, which is why the value is returned to the browser at initiation rather than being
     * hard-coded there.
     */
    private long expiryTtlMinutes = 5;
    private long reconciliationStaleMinutes = 30;
    private int outboxBatchSize = 50;

    public RazorpayConfig getRazorpay() {
        return razorpay;
    }

    public void setRazorpay(RazorpayConfig razorpay) {
        this.razorpay = razorpay;
    }

    public CashfreeConfig getCashfree() {
        return cashfree;
    }

    public void setCashfree(CashfreeConfig cashfree) {
        this.cashfree = cashfree;
    }

    public long getIdempotencyTtlHours() {
        return idempotencyTtlHours;
    }

    public void setIdempotencyTtlHours(long idempotencyTtlHours) {
        this.idempotencyTtlHours = idempotencyTtlHours;
    }

    public long getExpiryTtlMinutes() {
        return expiryTtlMinutes;
    }

    public void setExpiryTtlMinutes(long expiryTtlMinutes) {
        this.expiryTtlMinutes = expiryTtlMinutes;
    }

    public long getReconciliationStaleMinutes() {
        return reconciliationStaleMinutes;
    }

    public void setReconciliationStaleMinutes(long reconciliationStaleMinutes) {
        this.reconciliationStaleMinutes = reconciliationStaleMinutes;
    }

    public int getOutboxBatchSize() {
        return outboxBatchSize;
    }

    public void setOutboxBatchSize(int outboxBatchSize) {
        this.outboxBatchSize = outboxBatchSize;
    }

    /**
     * Razorpay credentials and flow switches.
     *
     * <p>{@code captureMode} controls order creation:
     * <ul>
     *   <li>{@code MANUAL} — order is created with {@code payment_capture=0}; the backend
     *       explicitly calls {@code POST /payments/:id/capture} after signature verification.
     *   <li>{@code AUTO} — order is created with {@code payment_capture=1}; Razorpay captures
     *       on authorization and the backend only verifies.
     * </ul>
     */
    public static class RazorpayConfig {
        private String keyId = "";
        private String keySecret = "";
        private String webhookSecret = "";
        private String captureMode = "MANUAL";
        private String callbackUrl = "";
        private boolean enabled = true;

        public String getKeyId() {
            return keyId;
        }

        public void setKeyId(String keyId) {
            this.keyId = keyId;
        }

        public String getKeySecret() {
            return keySecret;
        }

        public void setKeySecret(String keySecret) {
            this.keySecret = keySecret;
        }

        public String getWebhookSecret() {
            return webhookSecret;
        }

        public void setWebhookSecret(String webhookSecret) {
            this.webhookSecret = webhookSecret;
        }

        public String getCaptureMode() {
            return captureMode;
        }

        public void setCaptureMode(String captureMode) {
            this.captureMode = captureMode;
        }

        public boolean isAutoCapture() {
            return "AUTO".equalsIgnoreCase(captureMode);
        }

        public String getCallbackUrl() {
            return callbackUrl;
        }

        public void setCallbackUrl(String callbackUrl) {
            this.callbackUrl = callbackUrl;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        /**
         * True when credentials are present and look like real Razorpay keys.
         * A provider that is not configured must never be able to authorize a payment.
         */
        public boolean isConfigured() {
            return isUsable(keyId) && isUsable(keySecret);
        }

        /** True when webhook signature verification can actually be performed. */
        public boolean isWebhookConfigured() {
            return isUsable(webhookSecret);
        }
    }

    /**
     * Cashfree credentials, environment and redirect configuration.
     */
    public static class CashfreeConfig {
        private String appId = "";
        private String secretKey = "";
        private String environment = "SANDBOX";
        private String apiVersion = "2023-08-01";
        private String returnUrl = "";
        private boolean enabled = true;

        public String getBaseUrl() {
            if ("PRODUCTION".equalsIgnoreCase(environment)) {
                return "https://api.cashfree.com/pg";
            }
            return "https://sandbox.cashfree.com/pg";
        }

        /** Cashfree JS SDK mode string ({@code sandbox} | {@code production}). */
        public String getSdkMode() {
            return "PRODUCTION".equalsIgnoreCase(environment) ? "production" : "sandbox";
        }

        public String getAppId() {
            return appId;
        }

        public void setAppId(String appId) {
            this.appId = appId;
        }

        public String getSecretKey() {
            return secretKey;
        }

        public void setSecretKey(String secretKey) {
            this.secretKey = secretKey;
        }

        public String getEnvironment() {
            return environment;
        }

        public void setEnvironment(String environment) {
            this.environment = environment;
        }

        public String getApiVersion() {
            return apiVersion;
        }

        public void setApiVersion(String apiVersion) {
            this.apiVersion = apiVersion;
        }

        public String getReturnUrl() {
            return returnUrl;
        }

        public void setReturnUrl(String returnUrl) {
            this.returnUrl = returnUrl;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public boolean isConfigured() {
            return isUsable(appId) && isUsable(secretKey);
        }
    }

    /**
     * A credential is usable only when non-blank and not an obvious placeholder. This is what
     * removes the previous "placeholder secret silently disables verification" bypass.
     */
    private static boolean isUsable(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        String v = value.trim().toLowerCase();
        return !v.contains("placeholder") && !v.contains("mock") && !v.equals("changeme");
    }
}
