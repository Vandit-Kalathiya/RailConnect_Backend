package com.railconnect.insight_service.journey;

import com.railconnect.insight_service.ai.tools.BookingServiceClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies journey resolution: ownership, ambiguity, and the absence of sensitive data.
 * <p>
 * The three properties that matter: a caller can only reach their own journeys, an ambiguous request
 * is asked about rather than guessed, and a PNR or fare never enters the context that feeds the
 * model.
 */
@ExtendWith(MockitoExtension.class)
class JourneyContextServiceTest {

    @Mock
    private BookingServiceClient bookingServiceClient;

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");
    private JourneyContextService service;

    @BeforeEach
    void setUp() {
        service = new JourneyContextService(bookingServiceClient, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private BookingServiceClient.JourneySummary journey(String id, String status) {
        return new BookingServiceClient.JourneySummary(id, "12951", "Rajdhani Express",
                "NDLS", "MMCT", "2026-12-20", "3A", status);
    }

    private void callerHas(BookingServiceClient.JourneySummary... journeys) {
        when(bookingServiceClient.getJourneysForUser(anyString(), anyInt(), anyInt()))
                .thenReturn(Optional.of(List.of(journeys)));
    }

    // ------------------------------------------------------------ ownership

    @Test
    void anUnauthenticatedCallerIsDeniedWithoutQueryingTheSource() {
        var resolution = service.resolveJourney(null, "j-1");

        assertEquals(JourneyContextService.ResolutionStatus.DENIED, resolution.status());
        // With no identity there is no owner to scope by, so nothing may be fetched at all.
        verify(bookingServiceClient, never()).getJourneysForUser(anyString(), anyInt(), anyInt());
    }

    @Test
    void aBlankCallerIsTreatedAsUnauthenticated() {
        assertEquals(JourneyContextService.ResolutionStatus.DENIED,
                service.resolveJourney("   ", "j-1").status());
    }

    @Test
    void theCallerIdentityIsForwardedSoTheSourceScopesTheQuery() {
        callerHas(journey("j-1", "CONFIRMED"));

        service.resolveJourney("user-1", "j-1");

        // Scoping by the source is what prevents other passengers' data being held in memory here.
        verify(bookingServiceClient).getJourneysForUser("user-1", 0, 20);
    }

    @Test
    void aJourneyNotInTheCallersListIsNotFound() {
        // booking-service already scoped the list, so an id absent from it is either not theirs or
        // does not exist — and the two must be indistinguishable.
        callerHas(journey("j-1", "CONFIRMED"));

        var resolution = service.resolveJourney("user-1", "someone-elses-journey");

        assertEquals(JourneyContextService.ResolutionStatus.NOT_FOUND, resolution.status());
        assertNull(resolution.context());
    }

    @Test
    void crossUserAccessYieldsNoContext() {
        callerHas(journey("j-1", "CONFIRMED"));

        assertTrue(service.getContext("user-1", "j-999").isEmpty(),
                "a caller must not obtain a context for a journey they do not own");
    }

    // ------------------------------------------------------------ ambiguity

    @Test
    void multipleActiveJourneysProduceAnAmbiguityPromptNotAGuess() {
        callerHas(journey("j-1", "CONFIRMED"), journey("j-2", "CONFIRMED"));

        var resolution = service.resolveJourney("user-1", null);

        assertEquals(JourneyContextService.ResolutionStatus.AMBIGUOUS, resolution.status());
        assertEquals(2, resolution.options().size());
        assertNull(resolution.context(), "no journey may be selected on the caller's behalf");
        assertNotNull(resolution.message());
    }

    @Test
    void anExplicitIdResolvesEvenWhenSeveralJourneysAreActive() {
        callerHas(journey("j-1", "CONFIRMED"), journey("j-2", "CONFIRMED"));

        var resolution = service.resolveJourney("user-1", "j-2");

        assertEquals(JourneyContextService.ResolutionStatus.FOUND, resolution.status());
        assertEquals("j-2", resolution.context().journeyId());
    }

    @Test
    void aSingleActiveJourneyResolvesWithoutPrompting() {
        callerHas(journey("j-1", "CONFIRMED"), journey("j-old", "COMPLETED"));

        var resolution = service.resolveJourney("user-1", null);

        assertEquals(JourneyContextService.ResolutionStatus.FOUND, resolution.status());
        assertEquals("j-1", resolution.context().journeyId());
    }

    @Test
    void cancelledJourneysAreNotTreatedAsActive() {
        callerHas(journey("j-1", "CANCELLED"));

        var resolution = service.resolveJourney("user-1", null);

        assertEquals(JourneyContextService.ResolutionStatus.NOT_FOUND, resolution.status(),
                "describing a cancelled trip as upcoming would be wrong");
    }

    @Test
    void completedJourneysAreNotTreatedAsActive() {
        callerHas(journey("j-1", "COMPLETED"));

        assertEquals(JourneyContextService.ResolutionStatus.NOT_FOUND,
                service.resolveJourney("user-1", null).status());
    }

    @Test
    void noJourneysAtAllIsNotFound() {
        callerHas();

        assertEquals(JourneyContextService.ResolutionStatus.NOT_FOUND,
                service.resolveJourney("user-1", null).status());
    }

    // ------------------------------------------------------------ source availability

    @Test
    void anUnreachableSourceIsUnavailableNotEmpty() {
        when(bookingServiceClient.getJourneysForUser(anyString(), anyInt(), anyInt()))
                .thenReturn(Optional.empty());

        var resolution = service.resolveJourney("user-1", null);

        // "No journeys" and "we could not check" must not be the same answer.
        assertEquals(JourneyContextService.ResolutionStatus.UNAVAILABLE, resolution.status());
    }

    // ------------------------------------------------------------ sensitive data exclusion

    @Test
    void theContextCarriesNoPnrOrFare() {
        callerHas(journey("j-1", "CONFIRMED"));

        JourneyContext context = service.resolveJourney("user-1", "j-1").context();
        String prompt = context.toPromptContext();

        // A booking reference or payment amount in model context could be echoed back or logged.
        assertFalse(prompt.toLowerCase().contains("pnr"), "the prompt must not mention a PNR");
        assertFalse(prompt.toLowerCase().contains("fare"), "the prompt must not mention a fare");
        assertFalse(prompt.contains("2849102847"));
    }

    @Test
    void thePromptContextIncludesTheJourneyIdentityAndSource() {
        callerHas(journey("j-1", "CONFIRMED"));

        String prompt = service.resolveJourney("user-1", "j-1").context().toPromptContext();

        assertTrue(prompt.contains("12951"));
        assertTrue(prompt.contains("NDLS"));
        assertTrue(prompt.contains("MMCT"));
        assertTrue(prompt.contains("CONFIRMED"));
        assertTrue(prompt.contains("booking-service"), "each fact must carry its source");
    }

    @Test
    void thePromptStatesThatBackendFactsTakePrecedenceOverConversation() {
        callerHas(journey("j-1", "CONFIRMED"));

        String prompt = service.resolveJourney("user-1", "j-1").context().toPromptContext();

        // Without this, chat memory could override a fresher backend fact.
        assertTrue(prompt.contains("take precedence"),
                "the model must be told these facts win over conversation history");
    }

    // ------------------------------------------------------------ fact provenance

    @Test
    void anUnavailableFactIsLabelledRatherThanOmitted() {
        callerHas(journey("j-1", null));

        JourneyContext context = service.resolveJourney("user-1", "j-1").context();

        assertFalse(context.bookingStatus().available());
        assertTrue(context.toPromptContext().contains("unavailable"),
                "omitting an unavailable fact would leave the model to infer it");
    }

    @Test
    void disruptionIsUnavailableBecauseNoSourceIsWiredYet() {
        callerHas(journey("j-1", "CONFIRMED"));

        JourneyContext context = service.resolveJourney("user-1", "j-1").context();

        assertFalse(context.disruption().available(),
                "claiming 'no disruption' without a source would falsely reassure a passenger");
        assertTrue(context.toPromptContext().contains("Disruption: none reported"));
    }

    @Test
    void factsCarryRetrievalTimeAndSource() {
        callerHas(journey("j-1", "CONFIRMED"));

        Fact<String> status = service.resolveJourney("user-1", "j-1").context().bookingStatus();

        assertEquals("booking-service", status.source());
        assertEquals(NOW, status.retrievedAt());
        assertTrue(status.available());
    }

    // ------------------------------------------------------------ Fact semantics

    @Test
    void anUnknownAgeIsNotTreatedAsFresh() {
        // The whole point of tracking freshness is to avoid presenting an unverified reading as
        // current, so "we do not know when this was observed" must not pass a freshness check.
        Fact<String> fact = Fact.of("value", "source", null, NOW);

        assertNull(fact.age(NOW));
        assertFalse(fact.isFreshWithin(Duration.ofHours(1), NOW));
    }

    @Test
    void aRecentFactIsFreshAndAnOldOneIsNot() {
        Fact<String> recent = Fact.of("v", "s", NOW.minus(Duration.ofMinutes(5)), NOW);
        Fact<String> old = Fact.of("v", "s", NOW.minus(Duration.ofHours(3)), NOW);

        assertTrue(recent.isFreshWithin(Duration.ofMinutes(30), NOW));
        assertFalse(old.isFreshWithin(Duration.ofMinutes(30), NOW));
    }

    @Test
    void anUnavailableFactHasNoValueAndReportsItselfAsUnavailable() {
        Fact<String> fact = Fact.unavailable("source", NOW);

        assertFalse(fact.available());
        assertNull(fact.value());
        assertEquals("source", fact.source());
    }
}
