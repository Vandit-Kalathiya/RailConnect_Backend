package com.railconnect.insight_service.engagement.trigger;

/** Informs delivery timing/frequency-cap exemption (06, 08). */
public enum Severity {
    /** Operationally critical - never frequency-capped (delay, waitlist promotion). */
    TIME_SENSITIVE,
    STANDARD,
    LOW_URGENCY
}
