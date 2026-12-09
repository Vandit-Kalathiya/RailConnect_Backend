package com.railconnect.insight_service.station;

import com.railconnect.insight_service.ai.tools.CatalogServiceClient;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Verifies station intelligence: alias resolution, facility trust states, and the suppression of
 * data that has no real source.
 * <p>
 * The governing rule under test is that "we do not know" must never be rendered as "no". A passenger
 * deciding whether a station has a lift needs an affirmative answer to be trustworthy, which means
 * a missing or expired entry has to surface as UNKNOWN or STALE rather than as absence.
 */
@ExtendWith(MockitoExtension.class)
class StationIntelligenceServiceTest {

    @Mock
    private StationFacilityRepository facilityRepository;
    @Mock
    private StationAliasRepository aliasRepository;
    @Mock
    private CatalogServiceClient catalogServiceClient;

    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");
    private Clock clock;
    private StationIntelligenceService service;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new StationIntelligenceService(facilityRepository, aliasRepository,
                catalogServiceClient, clock);
        lenient().when(facilityRepository.findByStationCode(anyString())).thenReturn(List.of());
    }

    private void catalogKnows(String code, String name) {
        when(catalogServiceClient.getStation(code))
                .thenReturn(Optional.of(new CatalogServiceClient.StationInfo(code, name, "City", "State", "NR")));
    }

    private StationFacilityEntity facility(FacilityCategory category, FactStatus status,
                                           String source, Instant validTo) {
        StationFacilityEntity e = new StationFacilityEntity();
        e.setStationCode("NDLS");
        e.setCategory(category);
        e.setStatus(status);
        e.setSource(source);
        e.setDetail("near platform 1");
        e.setVerifiedAt(NOW.minus(Duration.ofDays(1)));
        e.setValidTo(validTo);
        return e;
    }

    // ------------------------------------------------------------ canonical resolution

    @Test
    void aCanonicalCodeResolvesDirectly() {
        catalogKnows("NDLS", "New Delhi");

        var resolved = service.resolveStation("NDLS");

        assertTrue(resolved.isPresent());
        assertEquals("NDLS", resolved.get().code());
        assertEquals("New Delhi", resolved.get().name());
        assertNull(resolved.get().resolvedFrom(), "a direct match is not an alias resolution");
    }

    @Test
    void anAliasResolvesToTheCanonicalCode() {
        // The catalog does not know the colloquial name, but the alias table does.
        lenient().when(catalogServiceClient.getStation(anyString())).thenReturn(Optional.empty());
        catalogKnows("CSMT", "Mumbai CSMT");
        // "Mumbai CS Central" normalises to mumbaicscentral (embedded letters are preserved).
        lenient().when(aliasRepository.findByAliasNormalized("mumbaicscentral"))
                .thenReturn(Optional.of(new StationAliasEntity("Mumbai CS Central", "CSMT")));

        var resolved = service.resolveStation("Mumbai CS Central");

        assertTrue(resolved.isPresent(), "the alias should have resolved to CSMT");
        assertEquals("CSMT", resolved.get().code());
        assertEquals("Mumbai CS Central", resolved.get().resolvedFrom(),
                "the alias used must be visible, so a resolution is never silent");
    }

    @Test
    void aliasMatchingIgnoresCasePunctuationAndSpacing() {
        lenient().when(catalogServiceClient.getStation(anyString())).thenReturn(Optional.empty());
        catalogKnows("MMCT", "Mumbai Central");
        // All three spellings normalise to the same key.
        lenient().when(aliasRepository.findByAliasNormalized("mumbaicentral"))
                .thenReturn(Optional.of(new StationAliasEntity("Mumbai Central", "MMCT")));

        assertTrue(service.resolveStation("MUMBAI-CENTRAL").isPresent());
        assertTrue(service.resolveStation("mumbai central").isPresent());
    }

    @Test
    void anUnknownStationResolvesToEmptyRatherThanAGuess() {
        // Guessing would send a passenger to the wrong station, which is worse than admitting it.
        lenient().when(catalogServiceClient.getStation(anyString())).thenReturn(Optional.empty());
        lenient().when(aliasRepository.findByAliasNormalized(anyString())).thenReturn(Optional.empty());

        assertTrue(service.resolveStation("Nowhereville").isEmpty());
        assertTrue(service.resolveStation(null).isEmpty());
        assertTrue(service.resolveStation("").isEmpty());
    }

    // ------------------------------------------------------------ facility trust states

    @Test
    void everyCategoryIsReportedIncludingUnknownOnes() {
        catalogKnows("NDLS", "New Delhi");
        when(facilityRepository.findByStationCode("NDLS"))
                .thenReturn(List.of(facility(FacilityCategory.LIFT, FactStatus.AVAILABLE, "catalog", null)));

        var dto = service.getIntelligence("NDLS").orElseThrow();

        assertEquals(FacilityCategory.values().length, dto.facilities().size(),
                "every category must be present so 'no data' is distinguishable from 'not present'");

        long unknownCount = dto.facilities().stream()
                .filter(f -> f.status() == FactStatus.UNKNOWN).count();
        assertEquals(FacilityCategory.values().length - 1, unknownCount,
                "categories with no registry entry must be UNKNOWN");
    }

    @Test
    void aMissingCategoryIsUnknownNotUnavailable() {
        catalogKnows("NDLS", "New Delhi");
        when(facilityRepository.findByStationCode("NDLS")).thenReturn(List.of());

        var dto = service.getIntelligence("NDLS").orElseThrow();
        var lift = dto.facilities().stream()
                .filter(f -> f.category() == FacilityCategory.LIFT).findFirst().orElseThrow();

        assertEquals(FactStatus.UNKNOWN, lift.status(),
                "absence of data must not be reported as 'the station has no lift'");
        assertNull(lift.source());
        assertFalse(lift.isTrustworthy());
    }

    @Test
    void anExpiredFactIsReportedStaleNotCurrent() {
        catalogKnows("NDLS", "New Delhi");
        when(facilityRepository.findByStationCode("NDLS"))
                .thenReturn(List.of(facility(FacilityCategory.CLOAKROOM, FactStatus.AVAILABLE,
                        "station-master-survey", NOW.minus(Duration.ofDays(1)))));

        var dto = service.getIntelligence("NDLS").orElseThrow();
        var cloakroom = dto.facilities().stream()
                .filter(f -> f.category() == FacilityCategory.CLOAKROOM).findFirst().orElseThrow();

        assertEquals(FactStatus.STALE, cloakroom.status(),
                "an expired assertion must not be presented as current");
        // The original claim is preserved so an operator can see what expired.
        assertEquals("near platform 1", cloakroom.detail());
        assertEquals("station-master-survey", cloakroom.source());
        assertFalse(cloakroom.isTrustworthy());
    }

    @Test
    void aFactWithNoExpiryNeverGoesStale() {
        catalogKnows("NDLS", "New Delhi");
        when(facilityRepository.findByStationCode("NDLS"))
                .thenReturn(List.of(facility(FacilityCategory.ATM, FactStatus.AVAILABLE, "catalog", null)));

        var dto = service.getIntelligence("NDLS").orElseThrow();
        var atm = dto.facilities().stream()
                .filter(f -> f.category() == FacilityCategory.ATM).findFirst().orElseThrow();

        assertEquals(FactStatus.AVAILABLE, atm.status());
        assertTrue(atm.isTrustworthy());
    }

    @Test
    void aVerifiedUnavailableFactIsTrustworthy() {
        // "The station genuinely has no lift" is a real answer, distinct from "we do not know".
        catalogKnows("NDLS", "New Delhi");
        when(facilityRepository.findByStationCode("NDLS"))
                .thenReturn(List.of(facility(FacilityCategory.ESCALATOR, FactStatus.UNAVAILABLE, "catalog", null)));

        var dto = service.getIntelligence("NDLS").orElseThrow();
        var escalator = dto.facilities().stream()
                .filter(f -> f.category() == FacilityCategory.ESCALATOR).findFirst().orElseThrow();

        assertEquals(FactStatus.UNAVAILABLE, escalator.status());
        assertTrue(escalator.isTrustworthy());
    }

    @Test
    void everyFactCarriesItsProvenanceAndAsOf() {
        catalogKnows("NDLS", "New Delhi");
        when(facilityRepository.findByStationCode("NDLS"))
                .thenReturn(List.of(facility(FacilityCategory.LIFT, FactStatus.AVAILABLE, "catalog", null)));

        var dto = service.getIntelligence("NDLS").orElseThrow();
        var lift = dto.facilities().stream()
                .filter(f -> f.category() == FacilityCategory.LIFT).findFirst().orElseThrow();

        assertEquals("catalog", lift.source());
        assertNotNull(lift.verifiedAt());
        assertEquals(NOW, lift.asOf());
    }

    // ------------------------------------------------------------ no fabricated data

    @Test
    void crowdLevelIsAlwaysSuppressedBecauseNoFeedExists() {
        catalogKnows("NDLS", "New Delhi");

        var dto = service.getIntelligence("NDLS").orElseThrow();

        assertNull(dto.crowdLevel(),
                "reporting a plausible crowd number with no feed would be fabrication");
        assertFalse(dto.crowdAvailable());
    }

    @Test
    void alertsAreEmptyAndExplicitlyUnavailable() {
        catalogKnows("NDLS", "New Delhi");

        var dto = service.getIntelligence("NDLS").orElseThrow();

        assertTrue(dto.alerts().isEmpty());
        assertFalse(dto.alertsAvailable(),
                "an empty list with alertsAvailable=false is honest; an empty list alone implies 'no alerts'");
    }

    @Test
    void anUnresolvableStationYieldsNoIntelligence() {
        lenient().when(catalogServiceClient.getStation(anyString())).thenReturn(Optional.empty());
        lenient().when(aliasRepository.findByAliasNormalized(anyString())).thenReturn(Optional.empty());

        assertTrue(service.getIntelligence("Nowhereville").isEmpty());
    }

    // ------------------------------------------------------------ recording

    @Test
    void recordingAFacilityRequiresASource() {
        // An assertion with no provenance cannot be evaluated for trust, so accepting one would
        // defeat the registry's purpose.
        assertThrows(IllegalArgumentException.class, () -> service.recordFacility(
                "NDLS", FacilityCategory.LIFT, FactStatus.AVAILABLE, "detail", null, "owner", null, null));
        assertThrows(IllegalArgumentException.class, () -> service.recordFacility(
                "NDLS", FacilityCategory.LIFT, FactStatus.AVAILABLE, "detail", "  ", "owner", null, null));
    }

    @Test
    void recordingAFacilityStampsVerifiedAt() {
        when(facilityRepository.findByStationCodeAndCategory("NDLS", FacilityCategory.LIFT))
                .thenReturn(Optional.empty());
        when(facilityRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var saved = service.recordFacility("NDLS", FacilityCategory.LIFT, FactStatus.AVAILABLE,
                "near platform 1", "station-master-survey", "NR", null, null);

        assertEquals(NOW, saved.getVerifiedAt());
        assertEquals("station-master-survey", saved.getSource());
    }

    @Test
    void recordingAFacilityReplacesTheExistingRow() {
        StationFacilityEntity existing = facility(FacilityCategory.LIFT, FactStatus.UNAVAILABLE, "old", null);
        when(facilityRepository.findByStationCodeAndCategory("NDLS", FacilityCategory.LIFT))
                .thenReturn(Optional.of(existing));
        when(facilityRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var saved = service.recordFacility("NDLS", FacilityCategory.LIFT, FactStatus.AVAILABLE,
                "now installed", "station-master-survey", "NR", null, null);

        assertEquals(FactStatus.AVAILABLE, saved.getStatus());
        assertEquals("now installed", saved.getDetail());
    }

    // ------------------------------------------------------------ aliases

    @Test
    void addingAnAliasStoresTheNormalisedForm() {
        when(aliasRepository.findByAliasNormalized("bombaycentral")).thenReturn(Optional.empty());
        when(aliasRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var saved = service.addAlias("Bombay Central", "MMCT");

        assertEquals("bombaycentral", saved.getAliasNormalized());
        assertEquals("MMCT", saved.getStationCode());
    }

    @Test
    void addingAnAliasWithNoUsableCharactersIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.addAlias("!!!", "MMCT"));
    }

    @Test
    void aliasNormalisationStripsEverythingButLettersAndDigits() {
        // Only non-alphanumerics are removed; embedded letters are preserved verbatim.
        assertEquals("mumbaicscentral", StationAliasEntity.normalize("Mumbai CS Central"));
        assertEquals("mumbaicentral", StationAliasEntity.normalize("mumbai-central"));
        assertEquals("mumbaicentral", StationAliasEntity.normalize("  MUMBAI   CENTRAL  "));
        assertEquals("mumbaicentral", StationAliasEntity.normalize("Mumbai_Central!"));
        assertNull(StationAliasEntity.normalize(null));
    }
}
