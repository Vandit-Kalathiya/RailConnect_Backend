package com.railconnect.simulation_service.infrastructure.bootstrap;

import com.railconnect.simulation_service.ai.model.OperationalIncident;
import com.railconnect.simulation_service.ai.rag.QdrantVectorStoreService;
import com.railconnect.simulation_service.infrastructure.persistence.repository.OperationalIncidentRepository;
import com.railconnect.simulation_service.simulation.delay.DelayCause;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.DefaultApplicationArguments;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SimulationDataInitializerTest {

    private com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository simulationRepository;
    private OperationalIncidentRepository incidentRepository;
    private QdrantVectorStoreService vectorStoreService;
    private SimulationDataInitializer initializer;

    @BeforeEach
    void setUp() {
        simulationRepository = Mockito.mock(com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository.class);
        incidentRepository = Mockito.mock(OperationalIncidentRepository.class);
        vectorStoreService = Mockito.mock(QdrantVectorStoreService.class);
        initializer = new SimulationDataInitializer(simulationRepository, incidentRepository, vectorStoreService);
    }

    @Test
    @DisplayName("Initializer indexes database incidents and classpath operational memory items into vector store")
    void runIndexesIncidentsAndPolicies() {
        OperationalIncident inc1 = OperationalIncident.builder()
                .id(UUID.randomUUID())
                .summary("Signal delay at Vadodara")
                .cause(DelayCause.SIGNAL_DELAY)
                .build();

        OperationalIncident inc2 = OperationalIncident.builder()
                .id(UUID.randomUUID())
                .summary("Platform congestion at Surat")
                .cause(DelayCause.PLATFORM_UNAVAILABILITY)
                .build();

        when(incidentRepository.findAll()).thenReturn(List.of(inc1, inc2));
        when(vectorStoreService.size()).thenReturn(0);

        initializer.run(new DefaultApplicationArguments());

        verify(vectorStoreService, times(1)).indexIncident(inc1);
        verify(vectorStoreService, times(1)).indexIncident(inc2);
        verify(vectorStoreService, atLeastOnce()).indexMemoryItem(any());
    }
}
