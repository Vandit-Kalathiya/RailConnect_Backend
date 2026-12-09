package com.railconnect.insight_service.station;

/**
 * Facility categories with a bounded vocabulary.
 * <p>
 * An enum rather than free text so a caller cannot invent a category, and so the "no data" case is
 * representable: every category exists in the vocabulary whether or not the registry has a row for
 * it, which is what lets a missing facility be reported as {@code UNKNOWN} instead of omitted.
 */
public enum FacilityCategory {
    LIFT,
    ESCALATOR,
    WHEELCHAIR_ACCESS,
    WAITING_ROOM,
    CLOAKROOM,
    RESTROOM,
    ACCESSIBLE_RESTROOM,
    FOOD_COURT,
    DRINKING_WATER,
    ATM,
    WIFI,
    PARKING,
    TAXI_STAND,
    METRO_CONNECT,
    MEDICAL_ROOM,
    ENQUIRY_OFFICE
}
