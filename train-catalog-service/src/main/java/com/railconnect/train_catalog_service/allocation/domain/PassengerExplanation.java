package com.railconnect.train_catalog_service.allocation.domain;

import java.util.List;

public record PassengerExplanation(
    String passengerId,
    String seatIdentifier,
    double allocationScore,
    AllocationQuality quality,
    List<String> reasons,
    List<String> tradeOffs,
    String status
) {}
