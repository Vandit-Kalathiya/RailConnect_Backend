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
import java.util.Optional;

/**
 * Operational analytics for staff dashboards.
 * <p>
 * The governing rule: every number shown to an operator is traceable to a persisted snapshot.
 * The previous implementation returned a complete fabricated dashboard (14,520 bookings,
 * ₹18.25M revenue, 48,500 active users) whenever no snapshot row existed, and hardcoded an
 * active-user count even when a real snapshot was present. Both are removed: absent data is now
 * reported as absent.
 */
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
                .orElseGet(this::noSnapshotAvailable);
    }

    @Override
    @Transactional(readOnly = true)
    public AiOperationalInsightDto getAiOperationalInsights() {
        AnalyticsDashboardDto dashboard = getAnalyticsDashboard();

        // Never ask the model to reason over figures that do not exist: it would produce a
        // confident narrative grounded in invented KPIs.
        if (!dashboard.isHasData()) {
            return noInsightAvailable("No analytics snapshot is available, so no operational insight can be derived.");
        }

        if (!aiProperties.getFeatures().isOperationalInsightsEnabled()) {
            return ruleBasedFallback(dashboard, "AI operational insights are currently disabled.");
        }

        String systemPrompt = """
                You are the RailConnect AI Chief Operations & Strategic Intelligence Analyst.
                Review the railway network KPI telemetry supplied by the user and produce an executive
                operational insight: a concise summary, concrete actionable recommendations, an overall
                network efficiency score between 0.0 and 1.0, and the single most congested corridor.
                Base every statement strictly on the supplied figures; do not invent metrics.
                """;

        String userPrompt = String.format(
                "Snapshot date: %s. Daily Bookings: %d, Daily Revenue: INR %s, Average Occupancy: %.2f%%, "
                        + "Cancellation Rate: %.2f%%, Top Origin: %s, Top Destination: %s. Generate operational insights.",
                dashboard.getSnapshotDate(),
                dashboard.getTotalBookings(),
                dashboard.getTotalRevenue(),
                dashboard.getAverageOccupancyRate() * 100,
                dashboard.getCancellationRate() * 100,
                dashboard.getTopOrigin(),
                dashboard.getTopDestination()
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
        } catch (RuntimeException ex) {
            log.warn("AI operational insight generation failed, using rule-based summary: {}", ex.getMessage());
            return ruleBasedFallback(dashboard, null);
        }
    }

    /**
     * Explicit "no data" dashboard. Carries zeroed metrics and a status that makes the absence
     * unambiguous, so a caller cannot mistake it for a real reading.
     */
    private AnalyticsDashboardDto noSnapshotAvailable() {
        return AnalyticsDashboardDto.builder()
                .snapshotDate(null)
                .totalBookings(0)
                .totalRevenue(BigDecimal.ZERO)
                .averageOccupancyRate(0.0)
                .cancellationRate(0.0)
                .topOrigin(null)
                .topDestination(null)
                .activeUsersCount(0)
                .activeUsersAvailable(false)
                .status("INSUFFICIENT_DATA")
                .message("No analytics snapshot has been recorded yet.")
                .asOf(null)
                .hasData(false)
                .build();
    }

    /** Insight response for the no-data case; carries no score or corridor claim. */
    private AiOperationalInsightDto noInsightAvailable(String reason) {
        return new AiOperationalInsightDto(reason, List.of(), 0.0, null);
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

    /**
     * Maps a persisted snapshot. {@code activeUsersCount} has no backing column, so it is
     * reported as unavailable rather than filled with a constant.
     */
    private AnalyticsDashboardDto mapToDto(AnalyticsSnapshot s) {
        return AnalyticsDashboardDto.builder()
                .snapshotDate(s.getSnapshotDate())
                .totalBookings(s.getTotalBookings())
                .totalRevenue(s.getTotalRevenue())
                .averageOccupancyRate(s.getAverageOccupancyRate())
                .cancellationRate(s.getCancellationRate())
                .topOrigin(s.getTopOrigin())
                .topDestination(s.getTopDestination())
                .activeUsersCount(0)
                .activeUsersAvailable(false)
                .status("AVAILABLE")
                .message(null)
                .asOf(s.getCreatedAt())
                .hasData(true)
                .build();
    }
}
