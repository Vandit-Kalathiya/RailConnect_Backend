package com.railconnect.insight_service.ai.rag.registry;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Verifies the knowledge registry: incremental re-ingestion, validity windows, and withdrawal.
 * <p>
 * The failure this replaces: a single Redis boolean that recorded only "has anything ever been
 * ingested?". A changed document was therefore never picked up, and a withdrawn policy stayed
 * retrievable forever.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Knowledge registry")
class KnowledgeRegistryServiceTest {

    @Mock
    private KnowledgeDocumentRepository documentRepository;
    @Mock
    private KnowledgeChunkRepository chunkRepository;

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");
    private KnowledgeRegistryService service;

    @BeforeEach
    void setUp() {
        service = new KnowledgeRegistryService(documentRepository, chunkRepository,
                Clock.fixed(NOW, ZoneOffset.UTC));
        lenient().when(documentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(chunkRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private KnowledgeDocumentEntity existing(String documentId, String hash, long indexVersion,
                                             KnowledgeStatus status) {
        KnowledgeDocumentEntity e = new KnowledgeDocumentEntity();
        e.setDocumentId(documentId);
        e.setOwnerTeam("ops");
        e.setVersion("1.0.0");
        e.setContentHash(hash);
        e.setIndexVersion(indexVersion);
        e.setStatus(status);
        e.setIngestedAt(NOW.minus(Duration.ofDays(1)));
        return e;
    }

    // ------------------------------------------------------------ incremental re-ingest

    @Test
    @DisplayName("a new document requires ingestion")
    void newDocumentRequiresIngestion() {
        when(documentRepository.findById("doc-1")).thenReturn(Optional.empty());

        var decision = service.register("doc-1", "ops", "1.0.0", "content", "en", "path.md",
                null, null, null);

        assertTrue(decision.contentChanged());
        assertEquals(1L, decision.indexVersion(), "a first ingestion starts at version 1");
    }

    @Test
    @DisplayName("unchanged content is not re-ingested")
    void unchangedContentIsNotReingested() {
        String content = "Baggage allowance is 35kg.";
        String hash = KnowledgeRegistryService.sha256(content);
        when(documentRepository.findById("doc-1"))
                .thenReturn(Optional.of(existing("doc-1", hash, 3, KnowledgeStatus.ACTIVE)));

        var decision = service.register("doc-1", "ops", "1.0.0", content, "en", "path.md",
                null, null, null);

        // This is the case the old boolean could not express, and the reason a changed document was
        // previously never picked up.
        assertFalse(decision.contentChanged());
        assertEquals(3L, decision.indexVersion(), "an unchanged document does not advance the version");
    }

    @Test
    @DisplayName("changed content advances the index version")
    void changedContentAdvancesVersion() {
        when(documentRepository.findById("doc-1"))
                .thenReturn(Optional.of(existing("doc-1", "oldhash", 3, KnowledgeStatus.ACTIVE)));

        var decision = service.register("doc-1", "ops", "2.0.0", "New content", "en", "path.md",
                null, null, null);

        assertTrue(decision.contentChanged());
        assertEquals(4L, decision.indexVersion(),
                "the version advances so the previous index can be identified and rolled back");
    }

    @Test
    @DisplayName("the content hash is stable and content-sensitive")
    void contentHashIsStableAndSensitive() {
        assertEquals(KnowledgeRegistryService.sha256("abc"), KnowledgeRegistryService.sha256("abc"));
        assertNotEquals(KnowledgeRegistryService.sha256("abc"), KnowledgeRegistryService.sha256("abd"));
        assertEquals(64, KnowledgeRegistryService.sha256("abc").length(), "SHA-256 hex is 64 chars");
    }

    @Test
    @DisplayName("a document with no content is rejected")
    void missingContentIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.register("doc-1", "ops", "1.0.0", null, "en", null, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.register(null, "ops", "1.0.0", "content", "en", null, null, null, null));
    }

    // ------------------------------------------------------------ validity windows

    @Test
    @DisplayName("an active in-window document is retrievable")
    void activeInWindowIsRetrievable() {
        KnowledgeDocumentEntity doc = existing("d", "h", 1, KnowledgeStatus.ACTIVE);
        doc.setEffectiveFrom(NOW.minus(Duration.ofDays(1)));
        doc.setEffectiveTo(NOW.plus(Duration.ofDays(1)));

        assertTrue(doc.isRetrievableAt(NOW));
    }

    @Test
    @DisplayName("an expired document is not retrievable")
    void expiredDocumentIsNotRetrievable() {
        KnowledgeDocumentEntity doc = existing("d", "h", 1, KnowledgeStatus.ACTIVE);
        doc.setEffectiveTo(NOW.minus(Duration.ofDays(1)));

        // A policy whose effective period has ended must not be presented as current guidance.
        assertFalse(doc.isRetrievableAt(NOW));
    }

    @Test
    @DisplayName("a future-dated document is not retrievable yet")
    void futureDocumentIsNotRetrievable() {
        KnowledgeDocumentEntity doc = existing("d", "h", 1, KnowledgeStatus.ACTIVE);
        doc.setEffectiveFrom(NOW.plus(Duration.ofDays(1)));

        assertFalse(doc.isRetrievableAt(NOW));
    }

    @Test
    @DisplayName("a document with no expiry never expires")
    void noExpiryNeverExpires() {
        KnowledgeDocumentEntity doc = existing("d", "h", 1, KnowledgeStatus.ACTIVE);

        assertTrue(doc.isRetrievableAt(NOW.plus(Duration.ofDays(3650))));
    }

    @Test
    @DisplayName("withdrawn and superseded documents are not retrievable")
    void nonActiveStatusesAreNotRetrievable() {
        assertFalse(existing("d", "h", 1, KnowledgeStatus.WITHDRAWN).isRetrievableAt(NOW));
        assertFalse(existing("d", "h", 1, KnowledgeStatus.SUPERSEDED).isRetrievableAt(NOW));
    }

    @Test
    @DisplayName("only retrievable documents are listed")
    void onlyRetrievableDocumentsAreListed() {
        KnowledgeDocumentEntity active = existing("a", "h", 1, KnowledgeStatus.ACTIVE);
        KnowledgeDocumentEntity expired = existing("b", "h", 1, KnowledgeStatus.ACTIVE);
        expired.setEffectiveTo(NOW.minus(Duration.ofDays(1)));
        when(documentRepository.findByStatus(KnowledgeStatus.ACTIVE))
                .thenReturn(List.of(active, expired));

        List<KnowledgeDocumentEntity> retrievable = service.retrievable();

        assertEquals(1, retrievable.size());
        assertEquals("a", retrievable.get(0).getDocumentId());
    }

    // ------------------------------------------------------------ withdrawal

    @Test
    @DisplayName("withdrawing a document marks it withdrawn rather than deleting it")
    void withdrawMarksRatherThanDeletes() {
        KnowledgeDocumentEntity doc = existing("d", "h", 1, KnowledgeStatus.ACTIVE);
        when(documentRepository.findById("d")).thenReturn(Optional.of(doc));

        assertTrue(service.withdraw("d"));

        // Kept as a state change: a retracted policy must stop being retrievable, but the record of
        // what was published and when has to survive for audit.
        assertEquals(KnowledgeStatus.WITHDRAWN, doc.getStatus());
        assertFalse(doc.isRetrievableAt(NOW));
    }

    @Test
    @DisplayName("withdrawing an unknown document reports failure")
    void withdrawUnknownDocumentReportsFailure() {
        when(documentRepository.findById("nope")).thenReturn(Optional.empty());

        assertFalse(service.withdraw("nope"));
    }

    // ------------------------------------------------------------ chunk ids and versioning

    @Test
    @DisplayName("chunk ids are stable and version-scoped")
    void chunkIdsAreStableAndVersionScoped() {
        // A re-ingest must overwrite the same ids rather than accumulating duplicates in the vector
        // store, but a new index version must not collide with the old one.
        assertEquals("doc#v1#0", KnowledgeRegistryService.chunkId("doc", 1, 0));
        assertEquals("doc#v1#0", KnowledgeRegistryService.chunkId("doc", 1, 0));
        assertNotEquals(KnowledgeRegistryService.chunkId("doc", 1, 0),
                KnowledgeRegistryService.chunkId("doc", 2, 0));
        assertNotEquals(KnowledgeRegistryService.chunkId("doc", 1, 0),
                KnowledgeRegistryService.chunkId("doc", 1, 1));
    }

    @Test
    @DisplayName("recording chunks removes the superseded version's records")
    void recordingChunksRemovesSuperseded() {
        when(documentRepository.findById("doc")).thenReturn(Optional.of(
                existing("doc", "h", 2, KnowledgeStatus.ACTIVE)));
        KnowledgeChunkEntity oldChunk = new KnowledgeChunkEntity();
        oldChunk.setId("doc#v1#0");
        oldChunk.setDocumentId("doc");
        oldChunk.setIndexVersion(1);
        when(chunkRepository.findByDocumentId("doc")).thenReturn(List.of(oldChunk));

        service.recordChunks("doc", 2, 3);

        // Leaving the old chunk records would let the model cite a policy that no longer exists.
        org.mockito.Mockito.verify(chunkRepository).deleteAll(any());
        org.mockito.Mockito.verify(chunkRepository, org.mockito.Mockito.times(3)).save(any());
    }

    @Test
    @DisplayName("the knowledge version reflects the highest index version")
    void knowledgeVersionReflectsHighestIndex() {
        when(documentRepository.findAll()).thenReturn(List.of(
                existing("a", "h", 2, KnowledgeStatus.ACTIVE),
                existing("b", "h", 5, KnowledgeStatus.ACTIVE)));

        // Used to key the semantic cache: a re-ingestion must invalidate cached answers.
        assertEquals(5L, service.knowledgeVersion());
    }

    @Test
    @DisplayName("an empty registry reports knowledge version zero")
    void emptyRegistryReportsZero() {
        when(documentRepository.findAll()).thenReturn(List.of());

        assertEquals(0L, service.knowledgeVersion());
    }

    // ------------------------------------------------------------ review overdue

    @Test
    @DisplayName("a document past its review date is reported overdue")
    void overdueReviewIsReported() {
        KnowledgeDocumentEntity overdue = existing("d", "h", 1, KnowledgeStatus.ACTIVE);
        overdue.setReviewDueAt(NOW.minus(Duration.ofDays(1)));
        when(documentRepository.findAll()).thenReturn(List.of(overdue));

        assertEquals(1, service.reviewOverdue().size());
        assertTrue(overdue.isReviewOverdueAt(NOW));
    }

    @Test
    @DisplayName("a document with no review date is never overdue")
    void noReviewDateIsNeverOverdue() {
        assertFalse(existing("d", "h", 1, KnowledgeStatus.ACTIVE).isReviewOverdueAt(NOW));
    }
}
