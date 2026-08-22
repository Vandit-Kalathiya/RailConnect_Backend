package com.railconnect.simulation_service.scheduling.conflict;

public enum ConflictType {
    TRACK_OVERLAP,
    SECTION_OVERLAP,
    PLATFORM_OVERLAP,
    JUNCTION_CONFLICT,
    HEADWAY_VIOLATION,
    ROLLING_STOCK_CONFLICT,
    OPPOSING_DIRECTION_CONFLICT
}
