package com.railconnect.insight_service.ai.rag.registry;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface KnowledgeDocumentRepository extends JpaRepository<KnowledgeDocumentEntity, String> {

    List<KnowledgeDocumentEntity> findByStatus(KnowledgeStatus status);

    List<KnowledgeDocumentEntity> findByOwnerTeam(String ownerTeam);
}
