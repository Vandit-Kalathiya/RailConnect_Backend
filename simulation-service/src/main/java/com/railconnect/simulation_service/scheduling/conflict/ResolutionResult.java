package com.railconnect.simulation_service.scheduling.conflict;

import com.railconnect.simulation_service.scheduling.timetable.Timetable;

public record ResolutionResult(
        boolean resolved,
        Timetable timetable,
        String strategyName,
        String rejectionReason
) {
    public static ResolutionResult resolved(Timetable timetable, String strategyName) {
        return new ResolutionResult(true, timetable, strategyName, null);
    }

    public static ResolutionResult rejected(String rejectionReason) {
        return new ResolutionResult(false, null, null, rejectionReason);
    }

    public boolean rejected() {
        return !resolved;
    }
}
