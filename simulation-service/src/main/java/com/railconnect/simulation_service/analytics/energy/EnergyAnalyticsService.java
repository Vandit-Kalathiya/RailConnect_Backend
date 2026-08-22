package com.railconnect.simulation_service.analytics.energy;

import com.railconnect.simulation_service.client.MasterCatalogService;
import com.railconnect.simulation_service.client.dto.CoachCatalogDto;
import com.railconnect.simulation_service.domain.train.TrainOperation;
import com.railconnect.simulation_service.infrastructure.persistence.repository.TrainOperationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EnergyAnalyticsService {

    private static final double SEC_KWH_PER_1000_GTKM = 18.5; // Standard modern electric traction
    private static final double REGENERATIVE_FACTOR = 0.20;    // 20% kinetic energy recovered via 3-phase regenerative braking
    private static final double CO2_SAVED_PER_KWH_KG = 0.85;   // kg CO2 saved per electric kWh vs diesel equivalent
    private static final double LOCOMOTIVE_WEIGHT_TONS = 120.0;
    private static final double COACH_WEIGHT_TONS = 45.0;

    private final TrainOperationRepository trainOperationRepository;
    private final MasterCatalogService masterCatalogService;

    public EnergyMetrics calculateEnergyMetrics(UUID simulationId) {
        List<TrainOperation> operations = trainOperationRepository.findBySimulationId(simulationId);
        if (operations.isEmpty()) {
            return new EnergyMetrics(simulationId, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        }

        double totalDistanceKm = 0.0;
        double totalGtkm = 0.0;

        for (TrainOperation op : operations) {
            List<CoachCatalogDto> coaches = masterCatalogService.getTrainCoaches(op.getTrainId());
            int coachCount = !coaches.isEmpty() ? coaches.size() : 16;
            double massTons = LOCOMOTIVE_WEIGHT_TONS + (coachCount * COACH_WEIGHT_TONS);

            // Default route distance baseline ~400km if not explicitly tracked
            double distance = 400.0;
            totalDistanceKm += distance;
            totalGtkm += (massTons * distance);
        }

        double tractionEnergy = (totalGtkm / 1000.0) * SEC_KWH_PER_1000_GTKM;
        double regenerated = tractionEnergy * REGENERATIVE_FACTOR;
        double netEnergy = tractionEnergy - regenerated;
        double sec = (totalGtkm > 0) ? (netEnergy / (totalGtkm / 1000.0)) : 0.0;
        double co2Saved = netEnergy * CO2_SAVED_PER_KWH_KG;
        double efficiency = tractionEnergy > 0 ? (regenerated * 100.0 / tractionEnergy) : 0.0;

        return new EnergyMetrics(
                simulationId,
                operations.size(),
                round(totalDistanceKm),
                round(totalGtkm),
                round(tractionEnergy),
                round(regenerated),
                round(netEnergy),
                round(sec),
                round(co2Saved),
                round(efficiency)
        );
    }

    private double round(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}
