package com.railconnect.insight_service.service;

import com.railconnect.insight_service.dto.AnalyticsDashboardDto;
import com.railconnect.insight_service.entity.AnalyticsSnapshot;
import com.railconnect.insight_service.repository.AnalyticsSnapshotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

@Service
public class AnalyticsServiceImpl implements AnalyticsService {

    private final AnalyticsSnapshotRepository snapshotRepository;

    public AnalyticsServiceImpl(AnalyticsSnapshotRepository snapshotRepository) {
        this.snapshotRepository = snapshotRepository;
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
