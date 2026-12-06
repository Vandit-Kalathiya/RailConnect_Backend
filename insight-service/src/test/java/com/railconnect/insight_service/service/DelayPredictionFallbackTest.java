package com.railconnect.insight_service.service;

import com.railconnect.insight_service.ai.AiChatService;
import com.railconnect.insight_service.ai.AiOutputValidator;
import com.railconnect.insight_service.ai.AiUnavailableException;
import com.railconnect.insight_service.ai.config.AiProperties;
import com.railconnect.insight_service.dto.DelayPredictionResponse;
import com.railconnect.insight_service.dto.ai.DelayPrediction;
import com.railconnect.insight_service.event.InsightEventPublisher;
import com.railconnect.insight_service.event.consumer.OperationalSignalService;
import com.railconnect.insight_service.telemetry.InfluxTelemetryQueryService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Guards the rule that a delay figure must come from a real, fresh observation.
 * <p>
 * The regression these tests exist for: the service previously returned hardcoded 5- or
 * 20-minute delays selected by train-number prefix when telemetry was missing, and published
 * a DELAY_ALERT from those constants. Both behaviours are asserted against here.
 */
@ExtendWith(MockitoExtension.class)
class DelayPredictionFallbackTest {

    @Mock
    private InsightEventPublisher insightEventPublisher;
    @Mock
    private AiChatService aiChatService;
    @Mock
    private OperationalSignalService operationalSignalService;
    @Mock
    private InfluxTelemetryQueryService influxTelemetryQueryService;

    private AiProperties aiProperties;
    private DelayPredictionServiceImpl service;

    @BeforeEach
    void setUp() {
        aiProperties = new AiProperties();
        service = new DelayPredictionServiceImpl(
                insightEventPublisher, aiChatService,
                new AiOutputValidator(Validation.buildDefaultValidatorFactory().getValidator()),
                aiProperties, operationalSignalService, influxTelemetryQueryService);
    }

    private void noLiveSignal() {
        when(operationalSignalService.latestDelay(anyString())).thenReturn(Optional.empty());
    }

    private void noTelemetry() {
        when(influxTelemetryQueryService.describeRecentDelayTrend(anyString())).thenReturn(Optional.empty());
    }

    // ---------------------------------------------------------------- no fabricated values

    @Test
    void trainNumberPrefixNoLongerProducesInventedDelays() {
        // These exact prefixes used to yield a hardcoded 5 or 20 minute delay.
        for (String trainNumber : new String[]{"12951", "22119", "20101", "12345", "99999"}) {
            noLiveSignal();
            noTelemetry();

            DelayPredictionResponse response = service.predictDelay(trainNumber, "NDLS", "MMCT");

            assertEquals("INSUFFICIENT_DATA", response.getStatus(),
                    "train " + trainNumber + " must report insufficient data, not an invented delay");
            assertEquals(0, response.getEstimatedDelayMinutes(),
                    "train " + trainNumber + " must not report a fabricated delay value");
            assertEquals("UNKNOWN", response.getDelayRisk());
            assertNull(response.getAsOf(), "no observation means no observation timestamp");
        }
    }

    @Test
    void insufficientDataResponseCarriesNoProvenanceAndIsFlaggedAdvisory() {
        noLiveSignal();
        noTelemetry();

        DelayPredictionResponse response = service.predictDelay("12951", "NDLS", "MMCT");

        assertEquals("UNAVAILABLE", response.getMethod());
        assertNull(response.getSource());
        assertNull(response.getFreshness());
        assertTrue(response.isAdvisoryOnly());
        assertNotNull(response.getExplanation());
    }

    // ---------------------------------------------------------------- alert suppression

    @Test
    void noDelayAlertIsPublishedWhenDataIsInsufficient() {
        noLiveSignal();
        noTelemetry();

        service.predictDelay("12951", "NDLS", "MMCT");

        verify(insightEventPublisher, never()).publishDelayAlert(anyString(), any());
    }

    @Test
    void noDelayAlertIsPublishedWhenPredictionsAreDisabledAndNoSignalExists() {
        aiProperties.getFeatures().setPredictionsEnabled(false);
        noLiveSignal();
        noTelemetry();

        DelayPredictionResponse response = service.predictDelay("12951", "NDLS", "MMCT");

        assertEquals("INSUFFICIENT_DATA", response.getStatus());
        verify(insightEventPublisher, never()).publishDelayAlert(anyString(), any());
    }

    @Test
    void alertIsSuppressedForADelayBelowTheDeterministicThreshold() {
        when(operationalSignalService.latestDelay("12951"))
                .thenReturn(Optional.of(new OperationalSignalService.DelaySignal("12951", 5, Instant.now())));
        aiProperties.getFeatures().setPredictionsEnabled(false);

        DelayPredictionResponse response = service.predictDelay("12951", "NDLS", "MMCT");

        assertEquals(5, response.getEstimatedDelayMinutes());
        assertEquals("LIVE_SIGNAL", response.getMethod());
        verify(insightEventPublisher, never()).publishDelayAlert(anyString(), any());
    }

    @Test
    void alertIsPublishedForALiveSignalAboveTheThreshold() {
        when(operationalSignalService.latestDelay("12951"))
                .thenReturn(Optional.of(new OperationalSignalService.DelaySignal("12951", 45, Instant.now())));
        aiProperties.getFeatures().setPredictionsEnabled(false);

        DelayPredictionResponse response = service.predictDelay("12951", "NDLS", "MMCT");

        assertEquals(45, response.getEstimatedDelayMinutes());
        assertEquals("HIGH", response.getDelayRisk());
        assertEquals("AVAILABLE", response.getStatus());
        verify(insightEventPublisher).publishDelayAlert(eq("12951"), any());
    }

    // ---------------------------------------------------------------- freshness

    @Test
    void staleLiveSignalIsTreatedAsNoSignal() {
        // Observed well beyond the freshness SLA.
        Instant longAgo = Instant.now().minus(Duration.ofHours(5));
        when(operationalSignalService.latestDelay("12951"))
                .thenReturn(Optional.of(new OperationalSignalService.DelaySignal("12951", 45, longAgo)));
        noTelemetry();

        DelayPredictionResponse response = service.predictDelay("12951", "NDLS", "MMCT");

        assertEquals("INSUFFICIENT_DATA", response.getStatus(),
                "a stale observation must not be presented as a current delay");
        verify(insightEventPublisher, never()).publishDelayAlert(anyString(), any());
    }

    @Test
    void liveSignalWithinFreshnessWindowIsUsedWithProvenance() {
        Instant observedAt = Instant.now().minus(Duration.ofMinutes(2));
        when(operationalSignalService.latestDelay("12951"))
                .thenReturn(Optional.of(new OperationalSignalService.DelaySignal("12951", 25, observedAt)));
        aiProperties.getFeatures().setPredictionsEnabled(false);

        DelayPredictionResponse response = service.predictDelay("12951", "NDLS", "MMCT");

        assertEquals("LIVE_SIGNAL", response.getMethod());
        assertEquals("AVAILABLE", response.getStatus());
        assertEquals(observedAt, response.getAsOf());
        assertNotNull(response.getFreshness());
        assertTrue(response.getFreshness() >= 0);
    }

    // ---------------------------------------------------------------- AI cannot override facts

    @Test
    void aiCannotAlterTheObservedDelayValue() {
        when(operationalSignalService.latestDelay("12951"))
                .thenReturn(Optional.of(new OperationalSignalService.DelaySignal("12951", 45, Instant.now())));
        // Model claims a wildly different figure; only its narrative may be adopted.
        when(aiChatService.generateStructured(anyString(), anyString(), eq(DelayPrediction.class)))
                .thenReturn(new DelayPrediction(5, "LOW", 0.99, "Looks fine to me."));

        DelayPredictionResponse response = service.predictDelay("12951", "NDLS", "MMCT");

        assertEquals(45, response.getEstimatedDelayMinutes(), "AI must not change the observed delay");
        assertEquals("HIGH", response.getDelayRisk(), "AI must not downgrade the observed risk");
        assertEquals("Looks fine to me.", response.getExplanation(), "AI may only supply the narrative");
        assertEquals("LIVE_SIGNAL", response.getMethod());
    }

    @Test
    void modelAssistedResultIsLabelledAndUsesHistoricalSource() {
        noLiveSignal();
        when(influxTelemetryQueryService.describeRecentDelayTrend("12951"))
                .thenReturn(Optional.of("Historically runs 12 minutes late on this corridor."));
        when(aiChatService.generateStructured(anyString(), anyString(), eq(DelayPrediction.class)))
                .thenReturn(new DelayPrediction(12, "MEDIUM", 0.8, "Consistent with corridor history."));

        DelayPredictionResponse response = service.predictDelay("12951", "NDLS", "MMCT");

        assertEquals("MODEL_ASSISTED", response.getMethod());
        assertEquals("AVAILABLE", response.getStatus());
        assertFalse("LIVE_SIGNAL".equals(response.getMethod()),
                "a model estimate must not be labelled as a live reading");
    }
}
