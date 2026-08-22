package com.railconnect.simulation_service.domain.train;

public enum CoachType {
    FIRST_AC("1A", 24),
    SECOND_AC("2A", 54),
    THIRD_AC("3A", 72),
    THIRD_AC_ECONOMY("3E", 83),
    AC_CHAIR_CAR("CC", 73),
    EXECUTIVE_CHAIR_CAR("EC", 56),
    SLEEPER("SL", 72),
    SECOND_SEATING("2S", 108),
    GENERAL("GEN", 100),
    PANTRY_CAR("PC", 0),
    LUGGAGE_BRAKE_VAN("SLR", 0);

    private final String code;
    private final int standardCapacity;

    CoachType(String code, int standardCapacity) {
        this.code = code;
        this.standardCapacity = standardCapacity;
    }

    public String getCode() {
        return code;
    }

    public int getStandardCapacity() {
        return standardCapacity;
    }
}
