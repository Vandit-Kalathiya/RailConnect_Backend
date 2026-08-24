package com.railconnect.insight_service.service;

import com.railconnect.insight_service.dto.AiOperationalInsightDto;
import com.railconnect.insight_service.dto.AnalyticsDashboardDto;

public interface AnalyticsService {

    AnalyticsDashboardDto getAnalyticsDashboard();

    AiOperationalInsightDto getAiOperationalInsights();
}
