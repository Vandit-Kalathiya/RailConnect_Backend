package com.railconnect.simulation_service.analytics.energy;

import java.util.UUID;

public record EnergyMetrics(
        UUID simulationId,
        int totalTrainsEvaluated,
        double totalDistanceKm,
        double grossTonneKm, // GTKM
        double totalTractionEnergyKwh,
        double regeneratedEnergyKwh,
        double netEnergyKwh,
        double specificEnergyConsumptionKwhPer1000Gtkm, // SEC
        double co2SavedVsDieselKg,
        double energyEfficiencyPercentage
) {}
