package com.railconnect.insight_service.event.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.common.context.MessagingTraceContext;
import com.railconnect.common.event.EventEnvelope;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Publishes an outbox row to Kafka and waits for the broker's acknowledgement.
 * <p>
 * The acknowledgement is the point of this class. A fire-and-forget {@code send} would report
 * success as soon as the record was buffered, so a broker-side rejection or an unavailable cluster
 * would still be recorded as delivered and the event would be lost. Waiting for the ack means the
 * outbox only marks a row published once Kafka has actually accepted it.
 */
@Component
public class KafkaOutboxMessagePublisher implements OutboxMessagePublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaOutboxMessagePublisher.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final long ackTimeoutMs;

    public KafkaOutboxMessagePublisher(
            KafkaTemplate<String, Object> kafkaTemplate,
            ObjectMapper objectMapper,
            @org.springframework.beans.factory.annotation.Value("${railconnect.outbox.ack-timeout-ms:10000}")
            long ackTimeoutMs) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.ackTimeoutMs = ackTimeoutMs;
    }

    @Override
    public void publish(OutboxEventEntity row) throws Exception {
        // Rehydrate the original envelope so consumers receive the same shape as before the outbox
        // existed; the stored JSON is the envelope, not a wrapper.
        EventEnvelope<?> envelope = objectMapper.readValue(row.getPayload(), EventEnvelope.class);

        // Propagate the trace on transport headers rather than only in the payload: a consumer that
        // cannot deserialize the body can still correlate the failure to the request that caused it.
        ProducerRecord<String, Object> record =
                new ProducerRecord<>(row.getTopic(), null, row.getAggregateId(), envelope);
        MessagingTraceContext.headersToPropagate()
                .forEach((key, value) -> record.headers().add(key, value));

        kafkaTemplate.send(record).get(ackTimeoutMs, TimeUnit.MILLISECONDS);

        log.debug("Published outbox event {} ({}) to '{}'", row.getId(), row.getEventType(), row.getTopic());
    }
}
