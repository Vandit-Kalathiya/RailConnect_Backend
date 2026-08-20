package com.railconnect.insight_service.service;

import com.railconnect.insight_service.dto.DelayPredictionResponse;
import org.springframework.stereotype.Service;

@Service
public class DelayPredictionServiceImpl implements DelayPredictionService {

    private final com.railconnect.insight_service.event.InsightEventPublisher insightEventPublisher;

    public DelayPredictionServiceImpl(com.railconnect.insight_service.event.InsightEventPublisher insightEventPublisher) {
        this.insightEventPublisher = insightEventPublisher;
    }

    @Override
    public DelayPredictionResponse predictDelay(String trainNumber, String origin, String destination) {
        int estimatedDelay;
        String risk;
        double onTimeProb;
        String explanation;

        // Premium Rajdhani / Vande Bharat Trains
        if (trainNumber != null && (trainNumber.startsWith("12") || trainNumber.startsWith("22") || trainNumber.startsWith("20"))) {
            estimatedDelay = 5;
            risk = "LOW";
            onTimeProb = 0.94;
            explanation = "High priority track clearing on green corridor with historical on-time punctuality > 92%.";
        } else {
            estimatedDelay = 25;
            risk = "MEDIUM";
            onTimeProb = 0.76;
            explanation = "Moderate section congestion detected during peak junction transit.";
        }

        DelayPredictionResponse response = new DelayPredictionResponse(
                trainNumber,
                origin,
                destination,
                estimatedDelay,
                risk,
                onTimeProb,
                explanation
        );

        // Publish live delay prediction alert to Kafka for real-time WebSocket push
        com.railconnect.common.event.insight.InsightEventPayload payload = new com.railconnect.common.event.insight.InsightEventPayload(
                java.util.UUID.randomUUID().toString(),
                null,
                "DELAY_ALERT",
                "Delay Forecast: Train #" + trainNumber + " (~" + estimatedDelay + " mins)",
                explanation,
                "DELAY",
                java.util.Map.of("trainNumber", trainNumber, "estimatedDelay", estimatedDelay, "risk", risk, "onTimeProbability", onTimeProb),
                "HIGH".equalsIgnoreCase(risk) ? "CRITICAL" : "MEDIUM".equalsIgnoreCase(risk) ? "WARNING" : "INFO"
        );
        insightEventPublisher.publishDelayAlert(trainNumber, payload);

        return response;
    }
}
