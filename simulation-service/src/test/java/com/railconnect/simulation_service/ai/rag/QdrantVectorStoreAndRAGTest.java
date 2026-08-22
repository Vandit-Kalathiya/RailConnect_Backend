package com.railconnect.simulation_service.ai.rag;

import com.railconnect.simulation_service.ai.model.OperationalIncident;
import com.railconnect.simulation_service.client.dto.TrainCatalogDto;
import com.railconnect.simulation_service.infrastructure.persistence.repository.OperationalIncidentRepository;
import com.railconnect.simulation_service.scheduling.conflict.Conflict;
import com.railconnect.simulation_service.scheduling.conflict.ConflictType;
import com.railconnect.simulation_service.simulation.delay.DelayCause;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QdrantVectorStoreAndRAGTest {

    private QdrantVectorStoreService vectorStore;
    private OperationalIncidentRepository incidentRepository;
    private DispatchRAGService ragService;

    @BeforeEach
    void setUp() {
        vectorStore = new QdrantVectorStoreService();
        incidentRepository = Mockito.mock(OperationalIncidentRepository.class);
        ragService = new DispatchRAGService(vectorStore, incidentRepository);
    }

    @Test
    @DisplayName("Qdrant vector store indexes incidents and performs semantic search")
    void indexAndSemanticSearch() {
        OperationalIncident inc1 = OperationalIncident.builder()
                .id(UUID.randomUUID())
                .summary("Single track section congestion between Vadodara and Surat due to signal failure")
                .cause(DelayCause.SIGNAL_DELAY)
                .sectionCode("BRC-ST")
                .stationCode("BRC")
                .resolutionApplied("Held passenger train at siding for 5 minutes")
                .delayRecoveredMinutes(8)
                .effectivenessScore(0.95)
                .build();

        OperationalIncident inc2 = OperationalIncident.builder()
                .id(UUID.randomUUID())
                .summary("Platform 2 occupied by late running express at Ahmedabad")
                .cause(DelayCause.PLATFORM_UNAVAILABILITY)
                .sectionCode("ADI-BRC")
                .stationCode("ADI")
                .resolutionApplied("Reassigned incoming train to Platform 4")
                .delayRecoveredMinutes(12)
                .effectivenessScore(0.90)
                .build();

        vectorStore.indexIncident(inc1);
        vectorStore.indexIncident(inc2);

        assertEquals(2, vectorStore.size());

        // Query related to signal delay on track
        List<HistoricalIncidentPrecedent> results = vectorStore.searchSimilar("signal delay congestion track", 5, 0.1);
        assertFalse(results.isEmpty());
        assertEquals(inc1.getId(), results.get(0).incidentId());
        assertTrue(results.get(0).similarityScore() > 0.0);
    }

    @Test
    @DisplayName("Spring AI VectorStore delegates ingestion and search when bean is available")
    void springAiVectorStoreDelegation() {
        VectorStore mockStore = Mockito.mock(VectorStore.class);
        ReflectionTestUtils.setField(vectorStore, "springAiVectorStore", mockStore);

        UUID incId = UUID.randomUUID();
        OperationalIncident inc = OperationalIncident.builder()
                .id(incId)
                .summary("Track maintenance speed restriction at Surat")
                .cause(DelayCause.TECHNICAL_ISSUE)
                .sectionCode("ST-BVI")
                .stationCode("ST")
                .resolutionApplied("Regulated speed profile")
                .delayRecoveredMinutes(5)
                .effectivenessScore(0.9)
                .build();

        vectorStore.indexIncident(inc);
        verify(mockStore).add(any());

        Document mockDoc = Document.builder()
                .id(incId.toString())
                .text("Track maintenance speed restriction at Surat")
                .metadata(Map.of("cause", "TECHNICAL_ISSUE", "resolutionApplied", "Regulated speed profile",
                        "delayRecoveredMinutes", 5, "effectivenessScore", 0.9))
                .score(0.94)
                .build();

        when(mockStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(mockDoc));

        List<HistoricalIncidentPrecedent> results = vectorStore.searchSimilar("speed restriction", 3, 0.5);
        assertFalse(results.isEmpty());
        assertEquals(incId, results.get(0).incidentId());
        assertEquals("Regulated speed profile", results.get(0).resolutionApplied());
        assertEquals(0.94, results.get(0).similarityScore());
    }

    @Test
    @DisplayName("DispatchRAGService extracts conflict terms and retrieves matching historical precedents")
    void ragRetrievePrecedents() {
        OperationalIncident inc = OperationalIncident.builder()
                .id(UUID.randomUUID())
                .summary("Track section overlap conflict for Rajdhani movement")
                .cause(DelayCause.TRACK_CONGESTION)
                .resolutionApplied("Shifted departure of following train")
                .delayRecoveredMinutes(10)
                .effectivenessScore(0.92)
                .build();

        vectorStore.indexIncident(inc);

        TrainCatalogDto rajdhani = TrainCatalogDto.builder().id(UUID.randomUUID().toString()).trainNumber("12951").trainType("RAJDHANI").build();
        Conflict conflict = Conflict.of(
                ConflictType.TRACK_OVERLAP,
                "Track section overlap between trains",
                UUID.randomUUID(),
                Instant.now(),
                Instant.now().plusSeconds(600),
                rajdhani,
                null
        );

        List<HistoricalIncidentPrecedent> retrieved = ragService.retrievePrecedents(conflict, 3);
        assertFalse(retrieved.isEmpty());
        assertEquals("Shifted departure of following train", retrieved.get(0).resolutionApplied());
    }
}
