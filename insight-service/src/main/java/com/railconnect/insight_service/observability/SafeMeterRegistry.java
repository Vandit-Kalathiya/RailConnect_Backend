package com.railconnect.insight_service.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * The only sanctioned way to record a metric in this service.
 * <p>
 * Wraps {@link MeterRegistry} so every tag passes through {@link TelemetryRedactor}: a tag whose
 * name is not on the allowlist is dropped, and a tag whose value contains sensitive data is
 * redacted. Callers cannot bypass it by accident because the underlying registry is not injected
 * anywhere else.
 * <p>
 * Dropping a disallowed tag is deliberately quiet at DEBUG and loud at WARN: silently discarding
 * data would hide a genuine instrumentation bug, while failing the request over a metric name would
 * be far worse than losing one dimension.
 */
@Component
public class SafeMeterRegistry {

    private static final Logger log = LoggerFactory.getLogger(SafeMeterRegistry.class);

    private final MeterRegistry registry;

    public SafeMeterRegistry(MeterRegistry registry) {
        this.registry = registry;
    }

    /**
     * Records one increment of a counter.
     *
     * @param name the metric name
     * @param tags alternating key/value pairs; disallowed keys are dropped, values are redacted
     */
    public void increment(String name, String... tags) {
        Counter.Builder builder = Counter.builder(name);
        applyTags(builder::tag, name, tags);
        builder.register(registry).increment();
    }

    /** Records a duration against a timer. */
    public void recordDuration(String name, Duration duration, String... tags) {
        Timer.Builder builder = Timer.builder(name);
        applyTags(builder::tag, name, tags);
        builder.register(registry).record(duration);
    }

    /** Starts a timer sample that must be stopped with {@link #stop(Timer.Sample, String, String...)}. */
    public Timer.Sample startTimer() {
        return Timer.start(registry);
    }

    /** Stops a sample started by {@link #startTimer()}. */
    public void stop(Timer.Sample sample, String name, String... tags) {
        Timer.Builder builder = Timer.builder(name);
        applyTags(builder::tag, name, tags);
        sample.stop(builder.register(registry));
    }

    /**
     * Applies only the tags that survive the policy, logging anything dropped so a misnamed metric
     * is discoverable rather than mysteriously missing a dimension.
     */
    private void applyTags(java.util.function.BiConsumer<String, String> tagSink, String metricName, String... tags) {
        if (tags == null || tags.length == 0) {
            return;
        }
        if (tags.length % 2 != 0) {
            // A malformed pair would silently shift every subsequent key/value.
            log.warn("Ignoring tags for metric '{}': expected key/value pairs but got {} values",
                    metricName, tags.length);
            return;
        }
        for (int i = 0; i < tags.length; i += 2) {
            String key = tags[i];
            String value = tags[i + 1];
            if (!TelemetryRedactor.isAllowedTagKey(key)) {
                log.debug("Dropping disallowed telemetry tag '{}' on metric '{}'", key, metricName);
                continue;
            }
            if (value == null) {
                continue;
            }
            tagSink.accept(key.trim(), TelemetryRedactor.sanitizeTagValue(value));
        }
    }
}
