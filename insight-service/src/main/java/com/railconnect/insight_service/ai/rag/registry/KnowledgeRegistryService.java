package com.railconnect.insight_service.ai.rag.registry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Governs which knowledge documents are ingested and retrievable (T21 / Notion Feature 07).
 * <p>
 * Replaces a single Redis "has anything been ingested?" boolean. That flag could not answer the
 * questions that matter for governed retrieval: <em>has this document changed</em>, <em>is this
 * version still in force</em>, and <em>which version did the model actually cite</em>. The registry
 * answers all three, and the content hash is what makes re-ingestion incremental rather than
 * all-or-nothing.
 */
@Service
public class KnowledgeRegistryService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeRegistryService.class);

    private final KnowledgeDocumentRepository documentRepository;
    private final KnowledgeChunkRepository chunkRepository;
    private final Clock clock;

    public KnowledgeRegistryService(KnowledgeDocumentRepository documentRepository,
                                    KnowledgeChunkRepository chunkRepository,
                                    Clock clock) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.clock = clock;
    }

    /**
     * Registers a document, deciding whether its content actually changed.
     *
     * @return the decision, including whether the caller needs to re-embed anything
     */
    @Transactional
    public IngestionDecision register(String documentId, String ownerTeam, String version,
                                      String content, String language, String sourcePath,
                                      Instant effectiveFrom, Instant effectiveTo, Instant reviewDueAt) {

        if (documentId == null || documentId.isBlank()) {
            throw new IllegalArgumentException("A knowledge document requires an id");
        }
        if (content == null) {
            throw new IllegalArgumentException("A knowledge document requires content");
        }

        Instant now = clock.instant();
        String hash = sha256(content);

        Optional<KnowledgeDocumentEntity> existing = documentRepository.findById(documentId);

        // Unchanged content: nothing to re-embed. This is the case the old boolean could not express,
        // and the reason a changed document was previously never picked up.
        if (existing.isPresent() && hash.equals(existing.get().getContentHash())) {
            log.debug("Knowledge document '{}' is unchanged (hash {})", documentId, hash);
            return new IngestionDecision(documentId, hash, false, existing.get().getIndexVersion(),
                    "Content is unchanged; no re-ingestion needed.");
        }

        long nextIndexVersion = existing
                .map(e -> e.getIndexVersion() + 1)
                .orElse(1L);

        KnowledgeDocumentEntity entity = existing.orElseGet(KnowledgeDocumentEntity::new);
        entity.setDocumentId(documentId);
        entity.setOwnerTeam(ownerTeam != null ? ownerTeam : "unknown");
        entity.setVersion(version != null ? version : "1.0.0");
        entity.setContentHash(hash);
        entity.setLanguage(language != null ? language : "en");
        entity.setEffectiveFrom(effectiveFrom);
        entity.setEffectiveTo(effectiveTo);
        entity.setReviewDueAt(reviewDueAt);
        entity.setStatus(KnowledgeStatus.ACTIVE);
        entity.setIndexVersion(nextIndexVersion);
        entity.setSourcePath(sourcePath);
        entity.setUpdatedAt(now);
        if (entity.getIngestedAt() == null) {
            entity.setIngestedAt(now);
        }
        documentRepository.save(entity);

        log.info("Knowledge document '{}' registered at index version {} (hash {})",
                documentId, nextIndexVersion, hash);
        return new IngestionDecision(documentId, hash, true, nextIndexVersion,
                "Content changed; re-ingestion required.");
    }

    /** Records the chunks produced for a document at a given index version. */
    @Transactional
    public void recordChunks(String documentId, long indexVersion, int chunkCount) {
        KnowledgeDocumentEntity document = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown knowledge document: " + documentId));

        // Chunks from the previous index version are removed from the registry so their ids are known
        // and can be deleted from the vector store: leaving them would let the model cite a policy
        // that no longer exists.
        List<KnowledgeChunkEntity> previous = chunkRepository.findByDocumentId(documentId).stream()
                .filter(c -> c.getIndexVersion() < indexVersion)
                .toList();
        if (!previous.isEmpty()) {
            chunkRepository.deleteAll(previous);
            log.info("Removed {} superseded chunk record(s) for document '{}'", previous.size(), documentId);
        }

        for (int i = 0; i < chunkCount; i++) {
            KnowledgeChunkEntity chunk = new KnowledgeChunkEntity();
            chunk.setId(chunkId(documentId, indexVersion, i));
            chunk.setDocumentId(documentId);
            chunk.setChunkIndex(i);
            chunk.setDocumentVersion(document.getVersion());
            chunk.setEffectiveFrom(document.getEffectiveFrom());
            chunk.setEffectiveTo(document.getEffectiveTo());
            chunk.setLanguage(document.getLanguage());
            chunk.setIndexVersion(indexVersion);
            chunk.setCreatedAt(clock.instant());
            chunkRepository.save(chunk);
        }
    }

    /**
     * The stable id for a chunk, used as its vector-store id.
     * <p>
     * Derived from document, index version and position, so a re-ingest overwrites the same ids
     * rather than accumulating duplicates in the vector store.
     */
    public static String chunkId(String documentId, long indexVersion, int chunkIndex) {
        return documentId + "#v" + indexVersion + "#" + chunkIndex;
    }

    /** Documents that may be retrieved right now. */
    @Transactional(readOnly = true)
    public List<KnowledgeDocumentEntity> retrievable() {
        Instant now = clock.instant();
        return documentRepository.findByStatus(KnowledgeStatus.ACTIVE).stream()
                .filter(d -> d.isRetrievableAt(now))
                .toList();
    }

    /**
     * Marks a document withdrawn.
     * <p>
     * Kept as a state change rather than a delete: a retracted policy must stop being retrievable
     * immediately, but the record of what was published, and when, has to survive for audit.
     */
    @Transactional
    public boolean withdraw(String documentId) {
        Instant now = clock.instant();
        return documentRepository.findById(documentId)
                .map(document -> {
                    document.setStatus(KnowledgeStatus.WITHDRAWN);
                    document.setUpdatedAt(now);
                    documentRepository.save(document);
                    log.info("Knowledge document '{}' withdrawn", documentId);
                    return true;
                })
                .orElse(false);
    }

    /**
     * The current index version across all documents.
     * <p>
     * Used to key the semantic cache: a re-ingestion changes the knowledge the model can draw on, so
     * any cached answer derived from the previous version must not be served.
     */
    @Transactional(readOnly = true)
    public long knowledgeVersion() {
        return documentRepository.findAll().stream()
                .mapToLong(KnowledgeDocumentEntity::getIndexVersion)
                .max()
                .orElse(0L);
    }

    /** Documents whose review date has passed. Surfaced so a stale policy is visible, not silent. */
    @Transactional(readOnly = true)
    public List<KnowledgeDocumentEntity> reviewOverdue() {
        Instant now = clock.instant();
        return documentRepository.findAll().stream()
                .filter(d -> d.isReviewOverdueAt(now))
                .toList();
    }

    /** SHA-256 of the content, hex-encoded. */
    public static String sha256(String content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    /**
     * Whether a document needs re-ingesting.
     *
     * @param contentChanged whether the content hash differs from the registered one
     * @param indexVersion   the index version the decision applies to
     */
    public record IngestionDecision(String documentId, String contentHash, boolean contentChanged,
                                    long indexVersion, String reason) {
    }
}
