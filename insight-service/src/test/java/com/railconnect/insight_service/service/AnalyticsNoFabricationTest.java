package com.railconnect.insight_service.service;

import com.railconnect.insight_service.ai.AiChatService;
import com.railconnect.insight_service.ai.AiOutputValidator;
import com.railconnect.insight_service.ai.AiUnavailableException;
import com.railconnect.insight_service.ai.config.AiProperties;
import com.railconnect.insight_service.dto.AiOperationalInsightDto;
import com.railconnect.insight_service.dto.AnalyticsDashboardDto;
import com.railconnect.insight_service.entity.AnalyticsSnapshot;
import com.railconnect.insight_service.repository.AnalyticsSnapshotRepository;
import jakarta.validation.Validation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Guards the rule that dashboard KPIs are traceable to a persisted snapshot.
 * <p>
 * The regression these tests exist for: with no snapshot the service returned a complete
 * fabricated dashboard (14,520 bookings, ₹18,250,000 revenue, 48,500 active users), and it
 * hardcoded 50,000 active users even when a real snapshot existed.
 */
@ExtendWith(MockitoExtension.class)
class AnalyticsNoFabricationTest {

    @Mock
    private AnalyticsSnapshotRepository snapshotRepository;
    @Mock
    private AiChatService aiChatService;

    private AiProperties aiProperties;
    private AnalyticsServiceImpl service;

    @BeforeEach
    void setUp() {
        aiProperties = new AiProperties();
        service = new AnalyticsServiceImpl(snapshotRepository, aiChatService,
                new AiOutputValidator(Validation.buildDefaultValidatorFactory().getValidator()),
                aiProperties);
    }

    private void noSnapshot() {
        when(snapshotRepository.findTopByOrderBySnapshotDateDesc()).thenReturn(Optional.empty());
    }

    // ------------------------------------------------------------ no fabricated dashboard

    @Test
    void noSnapshotReportsInsufficientDataInsteadOfInventedKpis() {
        noSnapshot();

        AnalyticsDashboardDto dto = service.getAnalyticsDashboard();

        assertEquals("INSUFFICIENT_DATA", dto.getStatus());
        assertFalse(dto.isHasData());
        assertEquals(0, dto.getTotalBookings());
        assertEquals(0, BigDecimal.ZERO.compareTo(dto.getTotalRevenue()));
        assertEquals(0.0, dto.getAverageOccupancyRate());
        assertEquals(0.0, dto.getCancellationRate());
        assertNull(dto.getTopOrigin());
        assertNull(dto.getTopDestination());
        assertNull(dto.getSnapshotDate());
        assertNull(dto.getAsOf());
        assertNotNull(dto.getMessage());
    }

    @Test
    void noSnapshotNeverReturnsThePreviouslyHardcodedValues() {
        noSnapshot();

        AnalyticsDashboardDto dto = service.getAnalyticsDashboard();

        // These exact constants used to be returned as if they were real operational data.
        assertFalse(dto.getTotalBookings() == 14520, "must not return the fabricated booking count");
        assertFalse(BigDecimal.valueOf(18250000.00).compareTo(dto.getTotalRevenue()) == 0,
                "must not return the fabricated revenue figure");
        assertFalse(dto.getAverageOccupancyRate() == 0.88, "must not return the fabricated occupancy");
        assertFalse(dto.getCancellationRate() == 0.04, "must not return the fabricated cancellation rate");
        assertFalse("NDLS".equals(dto.getTopOrigin()), "must not return the fabricated origin");
        assertFalse("MMCT".equals(dto.getTopDestination()), "must not return the fabricated destination");
        assertFalse(dto.getActiveUsersCount() == 48500, "must not return the fabricated active-user count");
    }

    // ------------------------------------------------------------ active users not invented

    @Test
    void activeUserCountIsNotHardcodedWhenASnapshotExists() {
        when(snapshotRepository.findTopByOrderBySnapshotDateDesc())
                .thenReturn(Optional.of(snapshot()));

        AnalyticsDashboardDto dto = service.getAnalyticsDashboard();

        assertEquals(0, dto.getActiveUsersCount(), "active users must not be a hardcoded constant");
        assertFalse(dto.isActiveUsersAvailable(),
                "active users must be flagged unavailable when there is no backing source");
        assertFalse(dto.getActiveUsersCount() == 50000, "the previous hardcoded value must be gone");
    }

    @Test
    void realSnapshotValuesArePassedThroughUnchanged() {
        when(snapshotRepository.findTopByOrderBySnapshotDateDesc())
                .thenReturn(Optional.of(snapshot()));

        AnalyticsDashboardDto dto = service.getAnalyticsDashboard();

        assertEquals("AVAILABLE", dto.getStatus());
        assertTrue(dto.isHasData());
        assertEquals(1200, dto.getTotalBookings());
        assertEquals(0, BigDecimal.valueOf(1500000.00).compareTo(dto.getTotalRevenue()));
        assertEquals(0.75, dto.getAverageOccupancyRate());
        assertEquals(0.03, dto.getCancellationRate());
        assertEquals("NDLS", dto.getTopOrigin());
        assertEquals("BCT", dto.getTopDestination());
        assertEquals(LocalDate.of(2026, 11, 30), dto.getSnapshotDate());
        assertNotNull(dto.getAsOf());
    }

    // ------------------------------------------------------------ AI must not reason on absent data

    @Test
    void aiIsNeverInvokedWhenNoSnapshotExists() {
        noSnapshot();

        AiOperationalInsightDto insight = service.getAiOperationalInsights();

        verify(aiChatService, never()).generateStructured(anyString(), anyString(), any());
        assertEquals(0.0, insight.getNetworkEfficiencyScore());
        assertNull(insight.getTopBottleneckCorridor());
        assertNotNull(insight.getSummary());
    }

    @Test
    void aiIsInvokedWithRealSnapshotData() {
        when(snapshotRepository.findTopByOrderBySnapshotDateDesc())
                .thenReturn(Optional.of(snapshot()));
        when(aiChatService.generateStructured(anyString(), anyString(), any()))
                .thenThrow(new AiUnavailableException("no provider"));

        AiOperationalInsightDto insight = service.getAiOperationalInsights();

        // The rule-based fallback still reflects the real snapshot rather than invented values.
        assertEquals(0.75, insight.getNetworkEfficiencyScore());
        assertEquals("NDLS-BCT", insight.getTopBottleneckCorridor());
    }

    private AnalyticsSnapshot snapshot() {
        return AnalyticsSnapshot.builder()
                .id("snap-1")
                .snapshotDate(LocalDate.of(2026, 11, 30))
                .totalBookings(1200)
                .totalRevenue(BigDecimal.valueOf(1500000.00))
                .averageOccupancyRate(0.75)
                .cancellationRate(0.03)
                .topOrigin("NDLS")
                .topDestination("BCT")
                .createdAt(Instant.parse("2026-11-30T18:00:00Z"))
                .build();
    }
}
