package com.railconnect.simulation_service.simulation.delay;

import org.springframework.stereotype.Component;

import java.util.Random;

@Component
public class DelayDistribution {

    public DelaySample sample(long seed) {
        Random rng = new Random(seed);
        double roll = rng.nextDouble(); // 0.0 to 1.0

        if (roll < 0.65) {
            // High probability: 0 to 2 min delay (0 min delay for majority of trains)
            int minutes = rng.nextInt(3); // 0, 1, or 2
            return new DelaySample(minutes, DelayCause.SIGNAL_DELAY, DelaySeverity.LOW);
        } else if (roll < 0.85) {
            // Moderate probability: 3 to 5 min delay
            int minutes = 3 + rng.nextInt(3); // 3, 4, 5
            return new DelaySample(minutes, DelayCause.STATION_CONGESTION, DelaySeverity.MEDIUM);
        } else if (roll < 0.95) {
            // Low probability: 6 to 15 min delay
            int minutes = 6 + rng.nextInt(10); // 6..15
            return new DelaySample(minutes, DelayCause.TRACK_CONGESTION, DelaySeverity.HIGH);
        } else {
            // Rare probability: 16 to 45 min delay
            int minutes = 16 + rng.nextInt(30); // 16..45
            return new DelaySample(minutes, DelayCause.TECHNICAL_ISSUE, DelaySeverity.CRITICAL);
        }
    }

    public record DelaySample(int minutes, DelayCause cause, DelaySeverity severity) {}
}
