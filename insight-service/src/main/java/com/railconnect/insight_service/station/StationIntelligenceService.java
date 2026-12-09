package com.railconnect.insight_service.station;

import com.railconnect.insight_service.ai.tools.CatalogServiceClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Station intelligence: canonical code resolution, verified facilities, and live alerts.
 * <p>
 * The governing rule is that every answer carries its provenance and trust state. A facility is only
 * reported as available or unavailable when a current, in-window registry entry asserts it;
 * otherwise the category is reported {@code UNKNOWN}. Crowd levels are always unavailable because no
 * feed exists — reporting a plausible-looking number would be precisely the fabrication the
 * blueprint forbids.
 */
@Service
public class StationIntelligenceService {

    private static final Logger log = LoggerFactory.getLogger(StationIntelligenceService.class);

    private final StationFacilityRepository facilityRepository;
    private final StationAliasRepository aliasRepository;
    private final CatalogServiceClient catalogServiceClient;
    private final Clock clock;

    public StationIntelligenceService(StationFacilityRepository facilityRepository,
                                      StationAliasRepository aliasRepository,
                                      CatalogServiceClient catalogServiceClient,
                                      Clock clock) {
        this.facilityRepository = facilityRepository;
        this.aliasRepository = aliasRepository;
        this.catalogServiceClient = catalogServiceClient;
        this.clock = clock;
    }

    /**
     * Resolves a station code from user input.
     * <p>
     * Tries the catalog directly first (a valid code or name), then the alias table. Returns empty
     * rather than a best guess when nothing matches: resolving "Mumbai" to the wrong station would
     * send a passenger to the wrong place, which is worse than admitting the ambiguity.
     */
    @Transactional(readOnly = true)
    public Optional<ResolvedStation> resolveStation(String input) {
        if (input == null || input.isBlank()) {
            return Optional.empty();
        }
        String trimmed = input.trim();

        // A canonical code, or a name the catalog recognises directly.
        Optional<CatalogServiceClient.StationInfo> direct = catalogServiceClient.getStation(trimmed.toUpperCase(Locale.ROOT));
        if (direct.isEmpty()) {
            direct = catalogServiceClient.getStation(trimmed);
        }
        if (direct.isPresent()) {
            return Optional.of(new ResolvedStation(direct.get().code(), direct.get().name(), null));
        }

        // Fall back to an alias.
        String normalized = StationAliasEntity.normalize(trimmed);
        if (normalized != null && !normalized.isBlank()) {
            Optional<StationAliasEntity> alias = aliasRepository.findByAliasNormalized(normalized);
            if (alias.isPresent()) {
                String code = alias.get().getStationCode();
                Optional<CatalogServiceClient.StationInfo> viaAlias = catalogServiceClient.getStation(code);
                return Optional.of(new ResolvedStation(code,
                        viaAlias.map(CatalogServiceClient.StationInfo::name).orElse(null), trimmed));
            }
        }

        log.debug("Could not resolve station input '{}' to a canonical code", input);
        return Optional.empty();
    }

    /**
     * Builds the intelligence answer for a station.
     * <p>
     * Every category in the vocabulary is returned, with {@code UNKNOWN} for any the registry has no
     * current entry for. Returning only the known categories would make "no data" indistinguishable
     * from "not present".
     */
    @Transactional(readOnly = true)
    public Optional<StationIntelligenceDto> getIntelligence(String stationInput) {
        Optional<ResolvedStation> resolved = resolveStation(stationInput);
        if (resolved.isEmpty()) {
            return Optional.empty();
        }
        ResolvedStation station = resolved.get();
        Instant now = clock.instant();

        return Optional.of(new StationIntelligenceDto(
                station.code(),
                station.name(),
                station.resolvedFrom(),
                buildFacilities(station.code(), now),
                // No authoritative live alert feed exists for stations yet. Reporting an empty list
                // with alertsAvailable=false is honest; a fabricated alert would not be.
                List.of(),
                false,
                null,
                false,
                now));
    }

    /**
     * Builds one entry per known category.
     * <p>
     * An entry past its validity window is downgraded to {@code STALE}, preserving the original
     * assertion in {@code detail} so an operator can see what the expired claim was.
     */
    private List<StationFacilityDto> buildFacilities(String stationCode, Instant now) {
        List<StationFacilityEntity> rows = facilityRepository.findByStationCode(stationCode);
        List<StationFacilityDto> facilities = new ArrayList<>(FacilityCategory.values().length);

        for (FacilityCategory category : FacilityCategory.values()) {
            Optional<StationFacilityEntity> row = rows.stream()
                    .filter(r -> r.getCategory() == category)
                    .findFirst();

            if (row.isEmpty()) {
                facilities.add(StationFacilityDto.unknown(category, now));
                continue;
            }

            StationFacilityEntity entity = row.get();
            FactStatus status = entity.isExpiredAt(now) ? FactStatus.STALE : entity.getStatus();
            facilities.add(new StationFacilityDto(
                    category,
                    status,
                    entity.getDetail(),
                    entity.getSource(),
                    entity.getOwner(),
                    entity.getVerifiedAt(),
                    entity.getValidTo(),
                    now));
        }
        return facilities;
    }

    /**
     * Records or updates a facility fact.
     * <p>
     * Replaces the existing row for the category rather than appending, so "current" stays
     * unambiguous. Requires a source: an assertion with no provenance cannot be evaluated for trust,
     * so accepting one would defeat the registry's purpose.
     */
    @Transactional
    public StationFacilityEntity recordFacility(String stationCode, FacilityCategory category,
                                                FactStatus status, String detail, String source,
                                                String owner, Instant validFrom, Instant validTo) {
        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("A facility fact requires a source to be trustworthy");
        }
        Instant now = clock.instant();
        StationFacilityEntity entity = facilityRepository
                .findByStationCodeAndCategory(stationCode, category)
                .orElseGet(StationFacilityEntity::new);

        entity.setStationCode(stationCode);
        entity.setCategory(category);
        entity.setStatus(status);
        entity.setDetail(detail);
        entity.setSource(source);
        entity.setOwner(owner);
        entity.setVerifiedAt(now);
        entity.setValidFrom(validFrom);
        entity.setValidTo(validTo);
        entity.setUpdatedAt(now);
        if (entity.getCreatedAt() == null) {
            entity.setCreatedAt(now);
        }
        return facilityRepository.save(entity);
    }

    /** Registers an alias for a station code. */
    @Transactional
    public StationAliasEntity addAlias(String alias, String stationCode) {
        String normalized = StationAliasEntity.normalize(alias);
        if (normalized == null || normalized.isBlank()) {
            throw new IllegalArgumentException("An alias must contain at least one letter or digit");
        }
        return aliasRepository.findByAliasNormalized(normalized)
                .orElseGet(() -> aliasRepository.save(new StationAliasEntity(alias, stationCode)));
    }

    /** A resolved canonical station. */
    public record ResolvedStation(String code, String name, String resolvedFrom) {
    }
}
