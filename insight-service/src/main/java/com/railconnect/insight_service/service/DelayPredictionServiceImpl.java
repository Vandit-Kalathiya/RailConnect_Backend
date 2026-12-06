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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Delay forecasting for a train.
 * <p>
 * The governing rule: a delay number is only ever derived from an observation that actually
 * exists and is fresh enough to mean something. When no such observation is available the
 * service says so explicitly and publishes no alert, rather than substituting a plausible-looking
 * constant. The earlier implementation returned hardcoded 5- or 20-minute figures chosen by
 * train-number prefix, which produced confident but entirely fabricated operational data.
 */
@Service
public class DelayPredictionServiceImpl implements DelayPredictionService {

    private static final Logger log = LoggerFactory.getLogger(DelayPredictionServiceImpl.class);

    /** Risk thresholds applied to an observed delay. Deterministic, never model-chosen. */
    private static final int RISK_LOW_MAX_MINUTES = 10;
    private static final int RISK_MEDIUM_MAX_MINUTES = 30;
    private static final int RISK_HIGH_MAX_MINUTES = 60;

    /** Delay at or above which a passenger-facing alert is warranted. */
    private static final int ALERT_MIN_DELAY_MINUTES = 20;

    private final InsightEventPublisher insightEventPublisher;
    private final AiChatService aiChatService;
    private final AiOutputValidator aiOutputValidator;
    private final AiProperties aiProperties;
    private final OperationalSignalService operationalSignalService;
    private final InfluxTelemetryQueryService influxTelemetryQueryService;

    /**
     * How long a live signal stays usable. Beyond this the observation is treated as absent:
     * a stale delay is worse than no delay, because it is acted on as though it were current.
     */
    @Value("${railconnect.ai.predictions.live-signal-freshness:PT30M}")
    private Duration liveSignalFreshness = Duration.ofMinutes(30);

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
        Optional<OperationalSignalService.DelaySignal> freshSignal = freshLiveSignal(trainNumber);
        boolean hasHistoricalTrend = influxTelemetryQueryService
                .describeRecentDelayTrend(trainNumber).isPresent();

        // No observation, and no history to reason from: there is nothing to forecast.
        if (freshSignal.isEmpty() && !hasHistoricalTrend) {
            return unavailable(trainNumber, origin, destination,
                    "No live delay signal or historical telemetry is available for this train, "
                            + "so a reliable delay forecast cannot be produced.");
        }

        DelayPredictionResponse response = freshSignal.isPresent()
                ? fromLiveSignal(trainNumber, origin, destination, freshSignal.get())
                : fromModel(trainNumber, origin, destination, freshSignal.orElse(null), hasHistoricalTrend);

        publishAlertIfWarranted(trainNumber, response);
        return response;
    }

    /** Derives the forecast directly from an observed signal. No model involved. */
    private DelayPredictionResponse fromLiveSignal(String trainNumber, String origin, String destination,
                                                   OperationalSignalService.DelaySignal signal) {
        int delay = signal.delayMinutes();
        String risk = riskFor(delay);
        double onTime = onTimeProbabilityFor(delay);

        DelayPredictionResponse response = DelayPredictionResponse.builder()
                .trainNumber(trainNumber)
                .origin(origin)
                .destination(destination)
                .estimatedDelayMinutes(delay)
                .delayRisk(risk)
                .onTimeProbability(onTime)
                .explanation("Derived directly from the latest live operational signal observed at "
                        + signal.observedAt() + ".")
                .method("LIVE_SIGNAL")
                .status("AVAILABLE")
                .source("simulation-service:simulation.delay.event")
                .asOf(signal.observedAt())
                .freshness(ageSeconds(signal.observedAt()))
                .advisoryOnly(true)
                .build();

        if (!aiProperties.getFeatures().isPredictionsEnabled()) {
            response.setExplanation(response.getExplanation()
                    + " AI enhancement is disabled; showing the observed value only.");
            return response;
        }

        // AI may add narrative, but it cannot change the number, risk or probability.
        try {
            DelayPrediction prediction = aiOutputValidator.requireValid(
                    aiChatService.generateStructured(systemPrompt(),
                            userPrompt(trainNumber, origin, destination), DelayPrediction.class));
            response.setExplanation(prediction.explanation());
        } catch (RuntimeException ex) {
            log.debug("Delay narrative unavailable for train '{}': {}", trainNumber, ex.getMessage());
        }
        return response;
    }

    /** Uses history when a live signal is absent; clearly labelled as model-assisted. */
    private DelayPredictionResponse fromModel(String trainNumber, String origin, String destination,
                                              OperationalSignalService.DelaySignal staleSignal,
                                              boolean hasHistoricalTrend) {
        if (!aiProperties.getFeatures().isPredictionsEnabled()) {
            return unavailable(trainNumber, origin, destination,
                    "Predictions are disabled and no live delay signal is available for this train.");
        }
        try {
            DelayPrediction prediction = aiOutputValidator.requireValid(
                    aiChatService.generateStructured(systemPrompt(),
                            userPrompt(trainNumber, origin, destination), DelayPrediction.class));

            return DelayPredictionResponse.builder()
                    .trainNumber(trainNumber)
                    .origin(origin)
                    .destination(destination)
                    .estimatedDelayMinutes(prediction.estimatedDelayMinutes())
                    .delayRisk(prediction.delayRisk())
                    .onTimeProbability(prediction.onTimeProbability())
                    .explanation(prediction.explanation())
                    .method("MODEL_ASSISTED")
                    .status("AVAILABLE")
                    .source("historical-telemetry:" + trainNumber)
                    .asOf(staleSignal != null ? staleSignal.observedAt() : null)
                    .freshness(staleSignal != null ? ageSeconds(staleSignal.observedAt()) : null)
                    .advisoryOnly(true)
                    .build();
        } catch (RuntimeException ex) {
            log.warn("Delay forecast unavailable for train '{}': {}", trainNumber, ex.getMessage());
            return unavailable(trainNumber, origin, destination,
                    "No live signal is available and the forecasting model could not be reached.");
        }
    }

    /**
     * An explicit "we do not know" result. Carries no delay figure and must not be rendered as one.
     */
    private DelayPredictionResponse unavailable(String trainNumber, String origin, String destination,
                                                String reason) {
        return DelayPredictionResponse.builder()
                .trainNumber(trainNumber)
                .origin(origin)
                .destination(destination)
                .estimatedDelayMinutes(0)
                .delayRisk("UNKNOWN")
                .onTimeProbability(0.0)
                .explanation(reason)
                .method("UNAVAILABLE")
                .status("INSUFFICIENT_DATA")
                .source(null)
                .asOf(null)
                .freshness(null)
                .advisoryOnly(true)
                .build();
    }

    /**
     * Publishes a delay alert only for an available forecast that clears a deterministic
     * threshold. An {@code INSUFFICIENT_DATA} result must never generate an alert: alerting on
     * an unknown delay is how fabricated numbers reach passengers.
     */
    private void publishAlertIfWarranted(String trainNumber, DelayPredictionResponse response) {
        if (!"AVAILABLE".equals(response.getStatus())) {
            log.debug("Suppressing delay alert for train '{}': status={}", trainNumber, response.getStatus());
            return;
        }
        if (response.getEstimatedDelayMinutes() < ALERT_MIN_DELAY_MINUTES) {
            log.debug("Suppressing delay alert for train '{}': delay {} below threshold {}",
                    trainNumber, response.getEstimatedDelayMinutes(), ALERT_MIN_DELAY_MINUTES);
            return;
        }

        int delay = response.getEstimatedDelayMinutes();
        InsightEventPayload payload = new InsightEventPayload(
                UUID.randomUUID().toString(), null, "DELAY_ALERT",
                "Delay Forecast: Train #" + trainNumber + " (~" + delay + " mins)",
                response.getExplanation(), "DELAY",
                Map.of("trainNumber", trainNumber,
                        "estimatedDelay", delay,
                        "risk", response.getDelayRisk(),
                        "onTimeProbability", response.getOnTimeProbability(),
                        "method", response.getMethod(),
                        "source", String.valueOf(response.getSource())),
                "CRITICAL".equalsIgnoreCase(response.getDelayRisk()) ? "CRITICAL"
                        : "HIGH".equalsIgnoreCase(response.getDelayRisk()) ? "WARNING" : "INFO");
        insightEventPublisher.publishDelayAlert(trainNumber, payload);
    }

    /** Returns the live signal only while it is fresh enough to act on. */
    private Optional<OperationalSignalService.DelaySignal> freshLiveSignal(String trainNumber) {
        return operationalSignalService.latestDelay(trainNumber)
                .filter(signal -> {
                    if (signal.observedAt() == null) {
                        return false;
                    }
                    boolean fresh = Duration.between(signal.observedAt(), Instant.now())
                            .compareTo(liveSignalFreshness) <= 0;
                    if (!fresh) {
                        log.debug("Live delay signal for train '{}' is stale (observed {})",
                                trainNumber, signal.observedAt());
                    }
                    return fresh;
                });
    }

    private static Long ageSeconds(Instant observedAt) {
        return observedAt == null ? null : Duration.between(observedAt, Instant.now()).toSeconds();
    }

    private static String riskFor(int delayMinutes) {
        if (delayMinutes <= RISK_LOW_MAX_MINUTES) {
            return "LOW";
        }
        if (delayMinutes <= RISK_MEDIUM_MAX_MINUTES) {
            return "MEDIUM";
        }
        if (delayMinutes <= RISK_HIGH_MAX_MINUTES) {
            return "HIGH";
        }
        return "CRITICAL";
    }

    private static double onTimeProbabilityFor(int delayMinutes) {
        return Math.max(0.05, 1.0 - (delayMinutes / 120.0));
    }

    private String systemPrompt() {
        return """
                You are the RailConnect AI Transit Delay & Section Congestion Forecaster.
                Ground your reasoning strictly in the live operational signals and historical telemetry
                supplied by the user (do not invent additional data). Classify delay risk as
                LOW, MEDIUM, HIGH, or CRITICAL and estimate the on-time probability between 0.0 and 1.0.
                If the supplied context contains no usable observation, state that a reliable
                forecast cannot be produced instead of estimating.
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
}
