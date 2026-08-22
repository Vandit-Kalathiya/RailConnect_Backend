package com.railconnect.simulation_service.simulation.position;

public class SpeedProfile {

    private final double maxSpeedKmh;
    private final double accelZoneFraction;
    private final double decelZoneFraction;

    public SpeedProfile(double maxSpeedKmh) {
        this(maxSpeedKmh, 0.15, 0.15);
    }

    public SpeedProfile(double maxSpeedKmh, double accelZoneFraction, double decelZoneFraction) {
        this.maxSpeedKmh = Math.max(30.0, maxSpeedKmh);
        this.accelZoneFraction = accelZoneFraction;
        this.decelZoneFraction = decelZoneFraction;
    }

    public double speedAt(double percentThroughSection) {
        percentThroughSection = Math.max(0.0, Math.min(1.0, percentThroughSection));

        if (percentThroughSection < accelZoneFraction) {
            double fraction = percentThroughSection / accelZoneFraction;
            return Math.max(20.0, maxSpeedKmh * fraction);
        } else if (percentThroughSection > (1.0 - decelZoneFraction)) {
            double fraction = (1.0 - percentThroughSection) / decelZoneFraction;
            return Math.max(20.0, maxSpeedKmh * fraction);
        } else {
            return maxSpeedKmh;
        }
    }

    public double getMaxSpeedKmh() {
        return maxSpeedKmh;
    }
}
