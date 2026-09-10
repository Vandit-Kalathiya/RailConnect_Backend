package com.railconnect.train_catalog_service.allocation.domain;

import java.util.List;

public record AllocationExplanation(
    List<PassengerExplanation> perPassenger,
    AllocationQuality overallQuality,
    double groupCohesionScore,
    List<String> overallReasons,
    List<String> overallTradeOffs
) {}
