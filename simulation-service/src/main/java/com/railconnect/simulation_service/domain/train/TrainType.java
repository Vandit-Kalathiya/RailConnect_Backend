package com.railconnect.simulation_service.domain.train;

public enum TrainType {
    RAJDHANI(1, 130.0),
    SHATABDI(1, 130.0),
    SUPERFAST(2, 110.0),
    EXPRESS(3, 90.0),
    REGIONAL(4, 80.0),
    INTERCITY(4, 85.0),
    PASSENGER(5, 60.0);

    private final int defaultPriority;
    private final double defaultMaxSpeedKmh;

    TrainType(int defaultPriority, double defaultMaxSpeedKmh) {
        this.defaultPriority = defaultPriority;
        this.defaultMaxSpeedKmh = defaultMaxSpeedKmh;
    }

    public int getDefaultPriority() {
        return defaultPriority;
    }

    public double getDefaultMaxSpeedKmh() {
        return defaultMaxSpeedKmh;
    }
}
