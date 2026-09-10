package com.railconnect.train_catalog_service.allocation.domain;

import java.util.Map;

public record ScoredCandidate(
    SeatCandidate candidate,
    double totalScore,
    Map<String, Double> breakdown
) {}
