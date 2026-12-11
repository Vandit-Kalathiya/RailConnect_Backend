package com.railconnect.insight_service.ai.rag;

/**
 * The version of the knowledge content shipped with this build.
 * <p>
 * Bump this whenever the files under {@code resources/knowledge} change. It is separate from the
 * per-document SHA-256 hash: the hash decides whether a document needs re-embedding, while this
 * version identifies the knowledge set as a whole and is what the semantic cache is keyed on — so
 * bumping it invalidates cached answers derived from the previous content.
 */
public final class KnowledgeVersions {

    /** The knowledge content version for this build. */
    public static final String CURRENT = "2026-01";

    private KnowledgeVersions() {
    }
}
