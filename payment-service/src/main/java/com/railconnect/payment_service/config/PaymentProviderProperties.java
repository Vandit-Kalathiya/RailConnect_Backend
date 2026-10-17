package com.railconnect.payment_service.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

@Configuration
@ConfigurationProperties(prefix = "railconnect.payment")
public class PaymentProviderProperties {

    private RazorpayConfig razorpay = new RazorpayConfig();
    private CashfreeConfig cashfree = new CashfreeConfig();
    private long idempotencyTtlHours = 24;
    private long expiryTtlMinutes = 15;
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

    public static class RazorpayConfig {
        private String keyId = "rzp_test_placeholder";
        private String keySecret = "rzp_secret_placeholder";
        private String webhookSecret = "rzp_webhook_secret_placeholder";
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

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    public static class CashfreeConfig {
        private String appId = "cf_test_app_placeholder";
        private String secretKey = "cf_secret_placeholder";
        private String environment = "SANDBOX";
        private String apiVersion = "2023-08-01";
        private boolean enabled = true;

        public String getBaseUrl() {
            if ("PRODUCTION".equalsIgnoreCase(environment)) {
                return "https://api.cashfree.com/pg";
            }
            return "https://sandbox.cashfree.com/pg";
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

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
