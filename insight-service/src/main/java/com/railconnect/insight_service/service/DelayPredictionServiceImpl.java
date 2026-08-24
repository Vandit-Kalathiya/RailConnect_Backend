package com.railconnect.insight_service.service;

import com.railconnect.common.event.insight.InsightEventPayload;
import com.railconnect.insight_service.ai.AiChatService;
import com.railconnect.insight_service.ai.AiOutputValidator;
import com.railconnect.insight_service.ai.AiUnavailableException;
import com.railconnect.insight_service.ai.config.AiProperties;
import com.railconnect.insight_service.dto.DelayPredictionResponse;
import com.railconnect.insight_service.dto.ai.DelayPrediction;
import com.railconnect.insight_service.event.InsightEventPublisher;
import com.railconnect.insight_service.event.consumer.OperationalSignalService;
import com.railconnect.insight_service.telemetry.InfluxTelemetryQueryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class DelayPredictionServiceImpl implements DelayPredictionService {

    private static final Logger log = LoggerFactory.getLogger(DelayPredictionServiceImpl.class);

    private final InsightEventPublisher insightEventPublisher;
    private final AiChatService aiChatService;
    private final AiOutputValidator aiOutputValidator;
    private final AiProperties aiProperties;
    private final OperationalSignalService operationalSignalService;
    private final InfluxTelemetryQueryService influxTelemetryQueryService;

    public DelayPredictionServiceImpl(InsightEventPublisher insightEventPublisher,
                                      AiChatService aiChatService,
                                      AiOutputValidator aiOutputValidator,
                                      AiProperties aiProperties,
                                      OperationalSignalService operationalSignalService,
                                      InfluxTelemetryQueryService influxTelemetryQueryService) {
        this.insightEventPublisher = insightEventPublisher;
        this.aiChatService = aiChatService;
        this.aiOutputValidator = aiOutputValidator;
        this.aiProperties = aiProperties;
        this.operationalSignalService = operationalSignalService;
        this.influxTelemetryQueryService = influxTelemetryQueryService;
    }

    @Override
    public DelayPredictionResponse predictDelay(String trainNumber, String origin, String destination) {
        int estimatedDelay;
        String risk;
        double onTimeProb;
        String explanation;

        if (aiProperties.getFeatures().isPredictionsEnabled()) {
            try {
                DelayPrediction prediction = aiOutputValidator.requireValid(
                        aiChatService.generateStructured(systemPrompt(), userPrompt(trainNumber, origin, destination), DelayPrediction.class));
                estimatedDelay = prediction.estimatedDelayMinutes();
                risk = prediction.delayRisk();
                onTimeProb = prediction.onTimeProbability();
                explanation = prediction.explanation();
            } catch (AiUnavailableException ex) {
                log.warn("Delay prediction AI unavailable for train '{}', using rule-based estimate: {}", trainNumber, ex.getMessage());
                RuleBasedEstimate fallback = ruleBasedEstimate(trainNumber);
                estimatedDelay = fallback.delay();
                risk = fallback.risk();
                onTimeProb = fallback.onTimeProbability();
                explanation = fallback.explanation();
            }
        } else {
            RuleBasedEstimate fallback = ruleBasedEstimate(trainNumber);
            estimatedDelay = fallback.delay();
            risk = fallback.risk();
            onTimeProb = fallback.onTimeProbability();
            explanation = "AI predictions are currently disabled. " + fallback.explanation();
        }

        DelayPredictionResponse response = new DelayPredictionResponse(
                trainNumber, origin, destination, estimatedDelay, risk, onTimeProb, explanation);

        InsightEventPayload payload = new InsightEventPayload(
                UUID.randomUUID().toString(), null, "DELAY_ALERT",
                "Delay Forecast: Train #" + trainNumber + " (~" + estimatedDelay + " mins)", explanation, "DELAY",
                Map.of("trainNumber", trainNumber, "estimatedDelay", estimatedDelay, "risk", risk, "onTimeProbability", onTimeProb),
                "HIGH".equalsIgnoreCase(risk) || "CRITICAL".equalsIgnoreCase(risk) ? "CRITICAL"
                        : "MEDIUM".equalsIgnoreCase(risk) ? "WARNING" : "INFO");
        insightEventPublisher.publishDelayAlert(trainNumber, payload);

        return response;
    }

    private String systemPrompt() {
        return """
                You are the RailConnect AI Transit Delay & Section Congestion Forecaster.
                Ground your reasoning strictly in the live operational signals and historical telemetry
                supplied by the user (do not invent additional data). Classify delay risk as
                LOW, MEDIUM, HIGH, or CRITICAL and estimate the on-time probability between 0.0 and 1.0.
                """;
    }

    private String userPrompt(String trainNumber, String origin, String destination) {
        StringBuilder context = new StringBuilder();
        context.append(String.format("Train Number: %s, Corridor: %s to %s.", trainNumber, origin, destination));

        Optional<OperationalSignalService.DelaySignal> liveSignal = operationalSignalService.latestDelay(trainNumber);
        liveSignal.ifPresentOrElse(
                s -> context.append(String.format(" Live simulation signal: currently running %d minute(s) behind schedule (observed %s).",
                        s.delayMinutes(), s.observedAt())),
                () -> context.append(" No live delay telemetry is currently available for this train."));

        influxTelemetryQueryService.describeRecentDelayTrend(trainNumber)
                .ifPresent(trend -> context.append(" ").append(trend));

        context.append(" Predict the estimated delay in minutes, delay risk level, on-time probability, and a short operational rationale.");
        return context.toString();
    }

    private record RuleBasedEstimate(int delay, String risk, double onTimeProbability, String explanation) {
    }

    /** Deterministic fallback used only when AI predictions are unavailable/disabled - never presented as AI output. */
    private RuleBasedEstimate ruleBasedEstimate(String trainNumber) {
        Optional<OperationalSignalService.DelaySignal> liveSignal = operationalSignalService.latestDelay(trainNumber);
        if (liveSignal.isPresent()) {
            int delay = liveSignal.get().delayMinutes();
            String risk = delay <= 10 ? "LOW" : delay <= 30 ? "MEDIUM" : delay <= 60 ? "HIGH" : "CRITICAL";
            double prob = Math.max(0.05, 1.0 - (delay / 120.0));
            return new RuleBasedEstimate(delay, risk, prob, "Rule-based estimate derived from the latest live simulation telemetry.");
        }
        boolean priorityTier = trainNumber != null
                && (trainNumber.startsWith("12") || trainNumber.startsWith("22") || trainNumber.startsWith("20"));
        return priorityTier
                ? new RuleBasedEstimate(5, "LOW", 0.94, "Rule-based estimate: Tier-1 priority service, no live delay telemetry available.")
                : new RuleBasedEstimate(20, "MEDIUM", 0.78, "Rule-based estimate: standard service, no live delay telemetry available.");
    }
}
