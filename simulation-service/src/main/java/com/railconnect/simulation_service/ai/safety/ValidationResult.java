package com.railconnect.simulation_service.ai.safety;

import com.railconnect.simulation_service.dispatch.DispatchActionType;

public record ValidationResult(
        boolean isValid,
        String report,
        DispatchActionType fallbackAction
) {
    public static ValidationResult valid(String report) {
        return new ValidationResult(true, report, null);
    }

    public static ValidationResult invalid(String reason, DispatchActionType fallback) {
        return new ValidationResult(false, reason, fallback != null ? fallback : DispatchActionType.HOLD);
    }
}
