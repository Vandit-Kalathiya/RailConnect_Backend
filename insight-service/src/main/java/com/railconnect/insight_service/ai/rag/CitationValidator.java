package com.railconnect.insight_service.ai.rag;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Validates that a model's citations refer to chunks that were actually retrieved (T21).
 * <p>
 * A model can cite a plausible-looking source that was never in its context — the same failure mode
 * as inventing a fact, but harder to notice because a citation lends it authority. A citation is
 * therefore only accepted when its id matches a chunk the retriever returned.
 */
@Component
public class CitationValidator {

    /**
     * Extracts the citation ids a response claims, in the form {@code [doc#vN#M]}.
     * <p>
     * Bounded by the bracket form the prompt asks for, so a stray hash in prose is not mistaken for
     * a citation.
     */
    public List<String> extractCitations(String response) {
        if (response == null || response.isBlank()) {
            return List.of();
        }
        List<String> found = new ArrayList<>();
        java.util.regex.Matcher matcher =
                java.util.regex.Pattern.compile("\\[([A-Za-z0-9._-]+#v\\d+#\\d+)]").matcher(response);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    /**
     * Checks the citations in a response against the chunks that were retrieved.
     *
     * @param retrievedChunkIds ids the retriever actually returned
     * @return the outcome, listing any citations that cannot be traced to a retrieved chunk
     */
    public ValidationResult validate(String response, Set<String> retrievedChunkIds) {
        List<String> citations = extractCitations(response);
        if (citations.isEmpty()) {
            // No citations is acceptable: the model may be answering from conversation context.
            // It is not the same as an invalid citation, and must not be reported as one.
            return new ValidationResult(true, List.of(), citations, "No citations claimed.");
        }

        List<String> invalid = citations.stream()
                .filter(c -> retrievedChunkIds == null || !retrievedChunkIds.contains(c))
                .distinct()
                .toList();

        if (!invalid.isEmpty()) {
            return new ValidationResult(false, invalid, citations,
                    "The response cites sources that were not retrieved: " + String.join(", ", invalid));
        }
        return new ValidationResult(true, List.of(), citations, "All citations trace to retrieved chunks.");
    }

    /**
     * Whether retrieval was strong enough to answer from.
     * <p>
     * Low similarity, or two chunks that disagree at similar scores, means the knowledge base does
     * not support a confident answer. Abstaining is the correct response; guessing from weak
     * retrieval is how a model states a policy that was never written.
     *
     * @param topScore     the best similarity score, or null when nothing was retrieved
     * @param secondScore  the next best score, used to detect conflicting matches
     */
    public RetrievalConfidence assessConfidence(Double topScore, Double secondScore) {
        if (topScore == null) {
            return RetrievalConfidence.INSUFFICIENT;
        }
        if (topScore < MIN_SIMILARITY) {
            return RetrievalConfidence.INSUFFICIENT;
        }
        // Two near-equal matches means the knowledge base holds competing answers; picking one
        // silently would present an arbitrary choice as settled policy.
        if (secondScore != null && Math.abs(topScore - secondScore) < CONFLICT_MARGIN) {
            return RetrievalConfidence.CONFLICTING;
        }
        return RetrievalConfidence.SUFFICIENT;
    }

    /** Below this similarity the knowledge base does not support an answer. */
    static final double MIN_SIMILARITY = 0.72;

    /** Two matches closer than this are treated as competing rather than ordered. */
    static final double CONFLICT_MARGIN = 0.02;

    /** How well the retrieved knowledge supports an answer. */
    public enum RetrievalConfidence {
        /** A clear, sufficiently similar match. */
        SUFFICIENT,
        /** Nothing retrieved, or nothing similar enough. */
        INSUFFICIENT,
        /** Several near-equal matches that may disagree. */
        CONFLICTING
    }

    /** The result of validating a response's citations. */
    public record ValidationResult(boolean valid, List<String> invalidCitations,
                                   List<String> allCitations, String message) {
    }
}
