package com.railconnect.train_catalog_service.allocation.optimization;

public enum AllocationStrategyType {
    FAST_1_2,
    MEDIUM_3_4,
    COMPLEX_5_6,
    CP_SAT_FALLBACK,
    DETERMINISTIC_FALLBACK
}
