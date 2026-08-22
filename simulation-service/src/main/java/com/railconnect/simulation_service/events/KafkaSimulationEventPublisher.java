package com.railconnect.simulation_service.events;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class KafkaSimulationEventPublisher implements SimulationEventPublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public KafkaSimulationEventPublisher(@Autowired(required = false) KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publishTrainState(TrainStateChangedEvent event) {
        if (event == null) return;
        log.debug("Publishing train state event: opId={}, state={}", event.trainOperationId(), event.state());
        sendAsync(TopicConstants.TRAIN_STATE_TOPIC, event.trainOperationId().toString(), event);
    }

    @Override
    public void publishDelayEvent(DelayInjectedEvent event) {
        if (event == null) return;
        log.debug("Publishing delay event: delayId={}, cause={}", event.delayId(), event.cause());
        sendAsync(TopicConstants.DELAY_EVENT_TOPIC, event.trainOperationId().toString(), event);
    }

    @Override
    public void publishDispatchDecision(DispatchDecisionEvent event) {
        if (event == null) return;
        log.debug("Publishing dispatch decision event: decisionId={}, action={}", event.decisionId(), event.actionType());
        sendAsync(TopicConstants.DISPATCH_DECISION_TOPIC, event.trainOperationId().toString(), event);
    }

    @Override
    public void publishClockTick(ClockTickEvent event) {
        if (event == null) return;
        sendAsync(TopicConstants.CLOCK_TICK_TOPIC, event.simulationId().toString(), event);
    }

    private void sendAsync(String topic, String key, Object payload) {
        if (kafkaTemplate != null) {
            try {
                kafkaTemplate.send(topic, key, payload);
            } catch (Exception e) {
                log.warn("Failed to send message to Kafka topic {}: {}", topic, e.getMessage());
            }
        }
    }
}
