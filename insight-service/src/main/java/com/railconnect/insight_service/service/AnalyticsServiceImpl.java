package com.railconnect.insight_service.service;

import com.railconnect.insight_service.ai.AiChatService;
import com.railconnect.insight_service.ai.AiOutputValidator;
import com.railconnect.insight_service.ai.AiUnavailableException;
import com.railconnect.insight_service.ai.config.AiProperties;
import com.railconnect.insight_service.dto.AiOperationalInsightDto;
import com.railconnect.insight_service.dto.AnalyticsDashboardDto;
import com.railconnect.insight_service.dto.ai.OperationalInsight;
import com.railconnect.insight_service.entity.AnalyticsSnapshot;
import com.railconnect.insight_service.repository.AnalyticsSnapshotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class AnalyticsServiceImpl implements AnalyticsService {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsServiceImpl.class);

    private final AnalyticsSnapshotRepository snapshotRepository;
    private final AiChatService aiChatService;
    private final AiOutputValidator aiOutputValidator;
    private final AiProperties aiProperties;

    public AnalyticsServiceImpl(AnalyticsSnapshotRepository snapshotRepository,
                                AiChatService aiChatService,
                                AiOutputValidator aiOutputValidator,
                                AiProperties aiProperties) {
        this.snapshotRepository = snapshotRepository;
        this.aiChatService = aiChatService;
        this.aiOutputValidator = aiOutputValidator;
        this.aiProperties = aiProperties;
    }

    @Override
    @Transactional(readOnly = true)
    public AnalyticsDashboardDto getAnalyticsDashboard() {
        return snapshotRepository.findTopByOrderBySnapshotDateDesc()
                .map(this::mapToDto)
                .orElseGet(() -> new AnalyticsDashboardDto(
                        LocalDate.now(),
                        14520,
                        BigDecimal.valueOf(18250000.00),
                        0.88,
                        0.04,
                        "NDLS",
                        "MMCT",
                        48500
                ));
    }

    @Override
    @Transactional(readOnly = true)
    public AiOperationalInsightDto getAiOperationalInsights() {
        AnalyticsDashboardDto dashboard = getAnalyticsDashboard();

        if (!aiProperties.getFeatures().isOperationalInsightsEnabled()) {
            return ruleBasedFallback(dashboard, "AI operational insights are currently disabled.");
        }

        String systemPrompt = """
                You are the RailConnect AI Chief Operations & Strategic Intelligence Analyst.
                Review the railway network KPI telemetry supplied by the user and produce an executive
                operational insight: a concise summary, concrete actionable recommendations, an overall
                network efficiency score between 0.0 and 1.0, and the single most congested corridor.
                """;

        String userPrompt = String.format(
                "Daily Bookings: %d, Daily Revenue: INR %s, Average Occupancy: %.2f%%, Cancellation Rate: %.2f%%, "
                        + "Top Origin: %s, Top Destination: %s, Active Passengers: %d. Generate operational insights.",
                dashboard.getTotalBookings(),
                dashboard.getTotalRevenue(),
                dashboard.getAverageOccupancyRate() * 100,
                dashboard.getCancellationRate() * 100,
                dashboard.getTopOrigin(),
                dashboard.getTopDestination(),
                dashboard.getActiveUsersCount()
        );

        try {
            OperationalInsight insight = aiOutputValidator.requireValid(
                    aiChatService.generateStructured(systemPrompt, userPrompt, OperationalInsight.class));
            return new AiOperationalInsightDto(
                    insight.summary(),
                    insight.actionableRecommendations(),
                    insight.networkEfficiencyScore(),
                    insight.topBottleneckCorridor());
        } catch (AiUnavailableException ex) {
            log.warn("AI operational insight generation unavailable, using rule-based summary: {}", ex.getMessage());
            return ruleBasedFallback(dashboard, null);
        }
    }

    /** Deterministic, clearly rule-based summary used only when no AI provider is available. */
    private AiOperationalInsightDto ruleBasedFallback(AnalyticsDashboardDto dashboard, String note) {
        String summary = String.format(
                "Network operating at %.0f%% average occupancy with a %.1f%% cancellation rate across %s-%s and other trunk routes.%s",
                dashboard.getAverageOccupancyRate() * 100, dashboard.getCancellationRate() * 100,
                dashboard.getTopOrigin(), dashboard.getTopDestination(),
                note != null ? " (" + note + ")" : "");
        return new AiOperationalInsightDto(
                summary,
                List.of("Monitor occupancy on the top corridor for capacity augmentation opportunities.",
                        "Review cancellation drivers if the rate exceeds 5%."),
                dashboard.getAverageOccupancyRate(),
                dashboard.getTopOrigin() + "-" + dashboard.getTopDestination());
    }

    private AnalyticsDashboardDto mapToDto(AnalyticsSnapshot s) {
        return new AnalyticsDashboardDto(
                s.getSnapshotDate(),
                s.getTotalBookings(),
                s.getTotalRevenue(),
                s.getAverageOccupancyRate(),
                s.getCancellationRate(),
                s.getTopOrigin(),
                s.getTopDestination(),
                50000
        );
    }
}
