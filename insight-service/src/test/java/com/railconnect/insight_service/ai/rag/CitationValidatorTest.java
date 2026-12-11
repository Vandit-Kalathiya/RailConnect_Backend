package com.railconnect.insight_service.ai.rag;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies citation validation and retrieval-confidence assessment.
 * <p>
 * Two properties matter. A model can cite a plausible source that was never retrieved — the same
 * failure as inventing a fact, but harder to notice because a citation lends it authority. And when
 * retrieval is weak or two chunks disagree, the correct answer is abstention: guessing from weak
 * retrieval is how a model states a policy that was never written.
 */
@DisplayName("Citation validation")
class CitationValidatorTest {

    private final CitationValidator validator = new CitationValidator();

    // ------------------------------------------------------------ extraction

    @Test
    @DisplayName("citations in the documented bracket form are extracted")
    void citationsAreExtracted() {
        List<String> found = validator.extractCitations(
                "Baggage allowance is 35kg [cancellation-refund-policy#v1#2].");

        assertEquals(List.of("cancellation-refund-policy#v1#2"), found);
    }

    @Test
    @DisplayName("multiple citations are all extracted")
    void multipleCitationsAreExtracted() {
        List<String> found = validator.extractCitations(
                "See [doc-a#v1#0] and also [doc-b#v2#3].");

        assertEquals(2, found.size());
    }

    @Test
    @DisplayName("a bare hash in prose is not mistaken for a citation")
    void bareHashIsNotACitation() {
        // The bracket form is required, so an ordinary reference in prose is not treated as a claim
        // about a retrieved chunk.
        assertTrue(validator.extractCitations("Issue #42 was fixed in v1.").isEmpty());
    }

    @Test
    @DisplayName("a response with no citations yields none")
    void noCitationsYieldsNone() {
        assertTrue(validator.extractCitations("The allowance is 35kg.").isEmpty());
        assertTrue(validator.extractCitations(null).isEmpty());
        assertTrue(validator.extractCitations("").isEmpty());
    }

    // ------------------------------------------------------------ validation

    @Test
    @DisplayName("a citation tracing to a retrieved chunk is valid")
    void validCitationPasses() {
        var result = validator.validate(
                "Allowance is 35kg [policy#v1#0].",
                Set.of("policy#v1#0"));

        assertTrue(result.valid());
        assertTrue(result.invalidCitations().isEmpty());
    }

    @Test
    @DisplayName("a citation to a chunk that was not retrieved is rejected")
    void fabricatedCitationIsRejected() {
        // The model cited a source that was never in its context. Accepting it would lend invented
        // guidance the authority of a citation.
        var result = validator.validate(
                "Allowance is 50kg [policy#v9#7].",
                Set.of("policy#v1#0"));

        assertFalse(result.valid());
        assertEquals(List.of("policy#v9#7"), result.invalidCitations());
    }

    @Test
    @DisplayName("a response with no citations is valid, not invalid")
    void noCitationsIsNotAnInvalidCitation() {
        // Answering from conversation context is legitimate; it is not the same as a bad citation.
        var result = validator.validate("The allowance is 35kg.", Set.of("policy#v1#0"));

        assertTrue(result.valid());
        assertTrue(result.allCitations().isEmpty());
    }

    @Test
    @DisplayName("one bad citation among good ones is reported")
    void mixedCitationsReportTheBadOne() {
        var result = validator.validate(
                "See [good#v1#0] and [invented#v1#1].",
                Set.of("good#v1#0"));

        assertFalse(result.valid());
        assertEquals(List.of("invented#v1#1"), result.invalidCitations());
        assertEquals(2, result.allCitations().size());
    }

    @Test
    @DisplayName("a duplicate bad citation is reported once")
    void duplicateBadCitationIsReportedOnce() {
        var result = validator.validate(
                "See [bad#v1#0] and [bad#v1#0].",
                Set.of());

        assertEquals(1, result.invalidCitations().size());
    }

    @Test
    @DisplayName("an empty retrieval set makes every citation invalid")
    void emptyRetrievalInvalidatesEverything() {
        var result = validator.validate("See [anything#v1#0].", Set.of());

        assertFalse(result.valid());
    }

    // ------------------------------------------------------------ confidence

    @Test
    @DisplayName("a strong, clear match is sufficient")
    void strongMatchIsSufficient() {
        assertEquals(CitationValidator.RetrievalConfidence.SUFFICIENT,
                validator.assessConfidence(0.91, 0.60));
    }

    @Test
    @DisplayName("nothing retrieved is insufficient")
    void noRetrievalIsInsufficient() {
        assertEquals(CitationValidator.RetrievalConfidence.INSUFFICIENT,
                validator.assessConfidence(null, null));
    }

    @Test
    @DisplayName("a weak match is insufficient rather than answered from")
    void weakMatchIsInsufficient() {
        // Below the threshold the knowledge base does not support an answer; abstaining is correct.
        assertEquals(CitationValidator.RetrievalConfidence.INSUFFICIENT,
                validator.assessConfidence(0.40, 0.30));
    }

    @Test
    @DisplayName("two near-equal matches are treated as conflicting")
    void nearEqualMatchesAreConflicting() {
        // The knowledge base holds competing answers; silently picking one would present an
        // arbitrary choice as settled policy.
        assertEquals(CitationValidator.RetrievalConfidence.CONFLICTING,
                validator.assessConfidence(0.88, 0.875));
    }

    @Test
    @DisplayName("a clear gap between the top two matches is not a conflict")
    void clearGapIsNotAConflict() {
        assertEquals(CitationValidator.RetrievalConfidence.SUFFICIENT,
                validator.assessConfidence(0.88, 0.70));
    }

    @Test
    @DisplayName("a single strong match with nothing to conflict with is sufficient")
    void singleStrongMatchIsSufficient() {
        assertEquals(CitationValidator.RetrievalConfidence.SUFFICIENT,
                validator.assessConfidence(0.95, null));
    }

    @Test
    @DisplayName("the threshold is at the boundary, not around it")
    void thresholdBoundaryIsExact() {
        assertEquals(CitationValidator.RetrievalConfidence.SUFFICIENT,
                validator.assessConfidence(CitationValidator.MIN_SIMILARITY, null));
        assertEquals(CitationValidator.RetrievalConfidence.INSUFFICIENT,
                validator.assessConfidence(CitationValidator.MIN_SIMILARITY - 0.001, null));
    }
}
