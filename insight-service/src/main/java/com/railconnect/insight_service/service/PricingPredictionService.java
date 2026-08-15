package com.railconnect.insight_service.service;

import com.railconnect.insight_service.dto.PricingPredictionRequest;
import com.railconnect.insight_service.dto.PricingPredictionResponse;

public interface PricingPredictionService {
    PricingPredictionResponse predictPrice(PricingPredictionRequest request);
}
