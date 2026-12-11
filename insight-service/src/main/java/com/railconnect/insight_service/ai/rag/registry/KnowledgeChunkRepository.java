package com.railconnect.insight_service.ai.rag.registry;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface KnowledgeChunkRepository extends JpaRepository<KnowledgeChunkEntity, String> {

    List<KnowledgeChunkEntity> findByDocumentId(String documentId);

    List<KnowledgeChunkEntity> findByDocumentIdAndIndexVersion(String documentId, long indexVersion);

    void deleteByDocumentId(String documentId);
}
