package com.railconnect.insight_service.engagement.config;

import com.railconnect.common.constant.KafkaTopics;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

/**
 * Kafka consumer error handling for the engagement pipeline.
 * <p>
 * Without this, a record that failed processing was retried by the container's default handler and
 * then logged and skipped, so a genuinely poisonous payload could never be inspected or replayed.
 * Here a failing record is retried a bounded number of times with exponential backoff and then
 * published to {@code insight.dlq} with its original topic/partition/offset in the headers.
 * <p>
 * The retry policy is bounded on purpose: unbounded retries would stall the partition indefinitely
 * and block every later record behind it.
 */
@Configuration
public class KafkaErrorHandlingConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaErrorHandlingConfig.class);

    /** Dead-letter topic for insight-service consumer failures. */
    public static final String INSIGHT_DLQ = KafkaTopics.INSIGHT_DLQ;

    /**
     * Recovers a failed record by publishing it to the DLQ, and records the failure durably.
     * <p>
     * The database row matters: without it a poison event exists only inside the DLQ topic, which an
     * operator cannot query from the application and will not notice. Recording it here means the
     * failure is visible in the same place as every other operational signal.
     */
    @Bean
    public DeadLetterPublishingRecoverer deadLetterPublishingRecoverer(
            KafkaTemplate<String, Object> kafkaTemplate,
            com.railconnect.insight_service.engagement.activity.ConsumedEventFailureRepository failureRepository) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, ex) -> {
                    log.error("Routing record from topic '{}' partition {} offset {} to '{}' after failure: {}",
                            record.topic(), record.partition(), record.offset(), INSIGHT_DLQ,
                            ex != null ? ex.getMessage() : "unknown");
                    recordConsumedFailure(failureRepository, record, ex);
                    return new TopicPartition(INSIGHT_DLQ, 0);
                });
        // Keep the original coordinates so a replay can be targeted and audited.
        recoverer.setAppendOriginalHeaders(true);
        return recoverer;
    }

    /**
     * Persists the failure, never letting a recording problem mask the original one — the record is
     * already being dead-lettered, and losing the audit row must not also fail the recovery.
     */
    private static void recordConsumedFailure(
            com.railconnect.insight_service.engagement.activity.ConsumedEventFailureRepository repository,
            org.apache.kafka.clients.consumer.ConsumerRecord<?, ?> record,
            Exception ex) {
        try {
            String eventId = null;
            Object value = record.value();
            if (value instanceof java.util.Map<?, ?> map && map.get("eventId") != null) {
                eventId = String.valueOf(map.get("eventId"));
            }
            repository.save(new com.railconnect.insight_service.engagement.activity.ConsumedEventFailureEntity(
                    eventId, record.topic(), record.partition(), record.offset(),
                    ex != null ? ex.getMessage() : "unknown", 0));
        } catch (Exception recordEx) {
            log.error("Could not record consumed-event failure for topic '{}' offset {}: {}",
                    record.topic(), record.offset(), recordEx.getMessage(), recordEx);
        }
    }

    /**
     * Bounded retry with exponential backoff, then dead-letter.
     *
     * @param maxRetries       number of retries before dead-lettering (0 = dead-letter immediately)
     * @param initialIntervalMs first backoff interval
     * @param multiplier       backoff growth factor
     * @param maxIntervalMs    backoff ceiling
     */
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(
            DeadLetterPublishingRecoverer recoverer,
            @Value("${railconnect.kafka.consumer.max-retries:3}") long maxRetries,
            @Value("${railconnect.kafka.consumer.retry-initial-ms:500}") long initialIntervalMs,
            @Value("${railconnect.kafka.consumer.retry-multiplier:2.0}") double multiplier,
            @Value("${railconnect.kafka.consumer.retry-max-ms:5000}") long maxIntervalMs) {

        ExponentialBackOff backOff = new ExponentialBackOff(initialIntervalMs, multiplier);
        backOff.setMaxInterval(maxIntervalMs);
        backOff.setMaxElapsedTime(calculateMaxElapsed(maxRetries, initialIntervalMs, multiplier, maxIntervalMs));

        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff);

        // Deserialization failures can never succeed on retry: the bytes are already unusable, so
        // retrying only delays the inevitable and blocks the partition. Send them straight to the DLQ.
        handler.addNotRetryableExceptions(
                org.springframework.kafka.support.serializer.DeserializationException.class,
                org.springframework.messaging.converter.MessageConversionException.class,
                IllegalArgumentException.class);

        log.info("Kafka error handling configured: maxRetries={}, initial={}ms, multiplier={}, max={}ms, dlq={}",
                maxRetries, initialIntervalMs, multiplier, maxIntervalMs, INSIGHT_DLQ);
        return handler;
    }

    /**
     * Converts a retry count into a wall-clock ceiling for the backoff.
     * The backoff library stops on elapsed time, so an unbounded elapsed time would mean unbounded
     * retries — exactly what this class exists to prevent.
     */
    private static long calculateMaxElapsed(long maxRetries, long initialMs, double multiplier, long maxMs) {
        if (maxRetries <= 0) {
            return 0L;
        }
        double total = 0;
        double interval = initialMs;
        for (long i = 0; i < maxRetries; i++) {
            total += Math.min(interval, maxMs);
            interval *= multiplier;
        }
        return (long) total;
    }
}
