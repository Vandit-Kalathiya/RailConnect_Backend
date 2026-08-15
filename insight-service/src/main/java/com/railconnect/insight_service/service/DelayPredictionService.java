package com.railconnect.insight_service.service;

import com.railconnect.insight_service.dto.DelayPredictionResponse;

public interface DelayPredictionService {
    DelayPredictionResponse predictDelay(String trainNumber, String origin, String destination);
}
