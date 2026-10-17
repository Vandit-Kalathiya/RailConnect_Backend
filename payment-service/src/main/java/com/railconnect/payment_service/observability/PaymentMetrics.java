package com.railconnect.payment_service.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Micrometer metrics collector for payment orchestration, provider calls, and refunds.
 */
@Component
public class PaymentMetrics {

    private final MeterRegistry meterRegistry;

    public PaymentMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    public void recordPaymentInitiated(String provider, String method) {
        Counter.builder("payment.initiated.total")
                .description("Total number of payment initiations")
                .tag("provider", provider != null ? provider : "UNKNOWN")
                .tag("method", method != null ? method : "UNKNOWN")
                .register(meterRegistry)
                .increment();
    }

    public void recordPaymentCompleted(String provider, String status) {
        Counter.builder("payment.completed.total")
                .description("Total number of finalized payments")
                .tag("provider", provider != null ? provider : "UNKNOWN")
                .tag("status", status != null ? status : "UNKNOWN")
                .register(meterRegistry)
                .increment();
    }

    public void recordProviderLatency(String provider, String operation, long latencyMs) {
        Timer.builder("payment.provider.latency")
                .description("Latency of external payment provider calls")
                .tag("provider", provider)
                .tag("operation", operation)
                .register(meterRegistry)
                .record(latencyMs, TimeUnit.MILLISECONDS);
    }

    public void recordRefundRequested(String provider) {
        Counter.builder("payment.refund.requested.total")
                .description("Total number of refunds requested")
                .tag("provider", provider != null ? provider : "UNKNOWN")
                .register(meterRegistry)
                .increment();
    }

    public void recordRefundCompleted(String provider, String status) {
        Counter.builder("payment.refund.completed.total")
                .description("Total number of refunds processed to terminal state")
                .tag("provider", provider != null ? provider : "UNKNOWN")
                .tag("status", status != null ? status : "UNKNOWN")
                .register(meterRegistry)
                .increment();
    }

    public void recordWebhookReceived(String provider, String outcome) {
        Counter.builder("payment.webhook.received.total")
                .description("Total number of webhooks received and evaluated")
                .tag("provider", provider != null ? provider : "UNKNOWN")
                .tag("outcome", outcome != null ? outcome : "UNKNOWN")
                .register(meterRegistry)
                .increment();
    }
}
