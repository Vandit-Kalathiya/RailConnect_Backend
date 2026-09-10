package com.railconnect.simulation_service.infrastructure.bootstrap;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.simulation_service.ai.model.OperationalIncident;
import com.railconnect.simulation_service.ai.rag.OperationalMemoryItem;
import com.railconnect.simulation_service.ai.rag.QdrantVectorStoreService;
import com.railconnect.simulation_service.domain.simulation.ClockMode;
import com.railconnect.simulation_service.domain.simulation.Simulation;
import com.railconnect.simulation_service.domain.simulation.SimulationStatus;
import com.railconnect.simulation_service.infrastructure.persistence.repository.OperationalIncidentRepository;
import com.railconnect.simulation_service.infrastructure.persistence.repository.SimulationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class SimulationDataInitializer implements ApplicationRunner {

    public static final UUID DEFAULT_SIMULATION_ID = UUID.fromString("a0000000-0000-4000-8000-000000000001");

    private final SimulationRepository simulationRepository;
    private final OperationalIncidentRepository operationalIncidentRepository;
    private final QdrantVectorStoreService qdrantVectorStoreService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public void run(ApplicationArguments args) {
        // 1. Ensure Default Simulation exists in database
        try {
            if (!simulationRepository.existsById(DEFAULT_SIMULATION_ID)) {
                Simulation defaultSim = Simulation.builder()
                        .id(DEFAULT_SIMULATION_ID)
                        .name("Mumbai - Ahmedabad Transit & High-Speed Corridor")
                        .status(SimulationStatus.CREATED)
                        .clockMode(ClockMode.REAL_TIME)
                        .speedFactor(1.0)
                        .seed(42L)
                        .simulationTime(Instant.now())
                        .build();
                simulationRepository.save(defaultSim);
                log.info("Initialized default simulation in database: id={}, name={}", DEFAULT_SIMULATION_ID, defaultSim.getName());
            }
        } catch (Exception e) {
            log.warn("Default simulation initialization check encountered error: {}", e.getMessage());
        }

        try {
            // 2. Prime Qdrant with Historical Operational Incidents from Database
            List<OperationalIncident> incidents = operationalIncidentRepository.findAll();
            int indexedIncidents = 0;
            for (OperationalIncident incident : incidents) {
                qdrantVectorStoreService.indexIncident(incident);
                indexedIncidents++;
            }

            // 3. Prime Qdrant with Railway Operating Policies, Station Quirks, & AI Outcomes
            int indexedKnowledgeItems = 0;
            ClassPathResource memoryResource = new ClassPathResource("data/qdrant_operational_memory.json");
            if (memoryResource.exists()) {
                try (InputStream is = memoryResource.getInputStream()) {
                    List<OperationalMemoryItem> memoryItems = objectMapper.readValue(is, new TypeReference<>() {});
                    for (OperationalMemoryItem item : memoryItems) {
                        qdrantVectorStoreService.indexMemoryItem(item);
                        indexedKnowledgeItems++;
                    }
                }
            }

            log.info("Successfully primed Spring AI Qdrant Vector Store with {} incidents and {} railway policy/station memory items (Total Vectors: {}).",
                    indexedIncidents, indexedKnowledgeItems, qdrantVectorStoreService.size());
        } catch (Exception e) {
            log.warn("Operational memory bootstrap indexing skipped or encountered non-fatal error: {}", e.getMessage());
        }
    }
}
