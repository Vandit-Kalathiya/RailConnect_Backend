package com.railconnect.simulation_service.infrastructure.bootstrap;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railconnect.simulation_service.ai.model.OperationalIncident;
import com.railconnect.simulation_service.ai.rag.OperationalMemoryItem;
import com.railconnect.simulation_service.ai.rag.QdrantVectorStoreService;
import com.railconnect.simulation_service.infrastructure.persistence.repository.OperationalIncidentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class SimulationDataInitializer implements ApplicationRunner {

    private final OperationalIncidentRepository operationalIncidentRepository;
    private final QdrantVectorStoreService qdrantVectorStoreService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public void run(ApplicationArguments args) {
        try {
            int initialCount = qdrantVectorStoreService.size();

            // 1. Prime Qdrant with Historical Operational Incidents from Database
            List<OperationalIncident> incidents = operationalIncidentRepository.findAll();
            int indexedIncidents = 0;
            for (OperationalIncident incident : incidents) {
                qdrantVectorStoreService.indexIncident(incident);
                indexedIncidents++;
            }

            // 2. Prime Qdrant with Railway Operating Policies, Station Quirks, & AI Outcomes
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
