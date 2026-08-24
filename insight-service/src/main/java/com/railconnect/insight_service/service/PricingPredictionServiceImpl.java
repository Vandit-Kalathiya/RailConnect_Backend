package com.railconnect.insight_service.service;

import com.railconnect.common.event.insight.InsightEventPayload;
import com.railconnect.insight_service.ai.AiChatService;
import com.railconnect.insight_service.ai.AiOutputValidator;
import com.railconnect.insight_service.ai.AiUnavailableException;
import com.railconnect.insight_service.ai.config.AiProperties;
import com.railconnect.insight_service.ai.tools.CatalogServiceClient;
import com.railconnect.insight_service.dto.PricingPredictionRequest;
import com.railconnect.insight_service.dto.PricingPredictionResponse;
import com.railconnect.insight_service.dto.ai.PricingInsight;
import com.railconnect.insight_service.event.InsightEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class PricingPredictionServiceImpl implements PricingPredictionService {

    private static final Logger log = LoggerFactory.getLogger(PricingPredictionServiceImpl.class);

    private final AiChatService aiChatService;
    private final AiOutputValidator aiOutputValidator;
    private final AiProperties aiProperties;
    private final InsightEventPublisher insightEventPublisher;
    private final CatalogServiceClient catalogServiceClient;

    public PricingPredictionServiceImpl(AiChatService aiChatService,
                                        AiOutputValidator aiOutputValidator,
                                        AiProperties aiProperties,
                                        InsightEventPublisher insightEventPublisher,
                                        CatalogServiceClient catalogServiceClient) {
        this.aiChatService = aiChatService;
        this.aiOutputValidator = aiOutputValidator;
        this.aiProperties = aiProperties;
        this.insightEventPublisher = insightEventPublisher;
        this.catalogServiceClient = catalogServiceClient;
    }

    @Override
    public PricingPredictionResponse predictPrice(PricingPredictionRequest request) {
        BigDecimal baseFare = request.getBaseFare() != null ? request.getBaseFare() : BigDecimal.valueOf(1500.00);
        LocalDate travelDate = request.getTravelDate() != null ? request.getTravelDate() : LocalDate.now().plusDays(7);
        long daysUntilDeparture = Math.max(0, ChronoUnit.DAYS.between(LocalDate.now(), travelDate));

        double multiplier;
        String demandLevel;
        String recommendation;

        if (aiProperties.getFeatures().isPredictionsEnabled()) {
            try {
                PricingInsight insight = aiOutputValidator.requireValid(aiChatService.generateStructured(
                        systemPrompt(), userPrompt(request, baseFare, travelDate, daysUntilDeparture), PricingInsight.class));
                multiplier = Math.round(insight.surgeMultiplier() * 100.0) / 100.0;
                demandLevel = insight.demandLevel();
                recommendation = insight.recommendation();
            } catch (AiUnavailableException ex) {
                log.warn("Pricing prediction AI unavailable, using rule-based estimate: {}", ex.getMessage());
                RuleBasedEstimate fallback = ruleBasedEstimate(daysUntilDeparture);
                multiplier = fallback.multiplier();
                demandLevel = fallback.demandLevel();
                recommendation = fallback.recommendation();
            }
        } else {
            RuleBasedEstimate fallback = ruleBasedEstimate(daysUntilDeparture);
            multiplier = fallback.multiplier();
            demandLevel = fallback.demandLevel();
            recommendation = "AI predictions are currently disabled. " + fallback.recommendation();
        }

        BigDecimal predictedFare = baseFare.multiply(BigDecimal.valueOf(multiplier)).setScale(2, RoundingMode.HALF_UP);

        if (multiplier >= 1.25 && request.getTrainNumber() != null) {
            InsightEventPayload payload = new InsightEventPayload(
                    UUID.randomUUID().toString(), null, "SURGE_PRICE_ALERT",
                    "Fare Surge Alert: Train #" + request.getTrainNumber() + " (" + multiplier + "x surge)",
                    recommendation, "PRICING",
                    Map.of("trainNumber", request.getTrainNumber(), "surgeMultiplier", multiplier,
                            "baseFare", baseFare, "predictedFare", predictedFare, "demandLevel", demandLevel),
                    "WARNING");
            insightEventPublisher.publishSurgePriceAlert(request.getTrainNumber(), payload);
        }

        return new PricingPredictionResponse(request.getTrainId(), request.getTravelClass(), baseFare,
                predictedFare, multiplier, demandLevel, recommendation);
    }

    private String systemPrompt() {
        return """
                You are the RailConnect AI Dynamic Pricing & Revenue Management Engine.
                Base your surge multiplier (0.5 - 3.0), demand classification (LOW/MEDIUM/HIGH/PEAK), and
                recommendation strictly on the real occupancy/availability and timing context provided by
                the user - never invent seat counts.
                """;
    }

    private String userPrompt(PricingPredictionRequest request, BigDecimal baseFare, LocalDate travelDate, long daysUntilDeparture) {
        StringBuilder context = new StringBuilder(String.format(
                "Train #%s, Route: %s -> %s, Travel Class: %s, Base Fare: INR %s, Travel Date: %s (%d days from today).",
                request.getTrainNumber() != null ? request.getTrainNumber() : "unknown",
                request.getOrigin() != null ? request.getOrigin() : "unknown",
                request.getDestination() != null ? request.getDestination() : "unknown",
                request.getTravelClass() != null ? request.getTravelClass() : "3A",
                baseFare, travelDate, daysUntilDeparture));

        if (request.getTrainId() != null) {
            Optional<CatalogServiceClient.AvailabilityInfo> availability = catalogServiceClient.getAvailability(
                    request.getTrainId(), travelDate.toString(), request.getTravelClass());
            availability.ifPresentOrElse(
                    a -> context.append(String.format(" Live inventory: status=%s, available=%s, RAC=%s, waitlist=%s.",
                            a.status(), a.availableCount(), a.racCount(), a.waitlistCount())),
                    () -> context.append(" Live inventory data is currently unavailable for this train/class."));
        }
        context.append(" Estimate the dynamic price surge and provide a recommendation grounded in this data.");
        return context.toString();
    }

    private record RuleBasedEstimate(double multiplier, String demandLevel, String recommendation) {
    }

    private RuleBasedEstimate ruleBasedEstimate(long daysUntilDeparture) {
        if (daysUntilDeparture <= 1) {
            return new RuleBasedEstimate(1.40, "PEAK", "Rule-based estimate: departure is imminent, demand typically peaks.");
        } else if (daysUntilDeparture <= 3) {
            return new RuleBasedEstimate(1.25, "HIGH", "Rule-based estimate: demand typically rises sharply within 3 days of departure.");
        } else if (daysUntilDeparture <= 7) {
            return new RuleBasedEstimate(1.10, "MEDIUM", "Rule-based estimate: normal seasonal booking velocity expected.");
        }
        return new RuleBasedEstimate(1.0, "LOW", "Rule-based estimate: early-booking window, no surge expected.");
    }
}
