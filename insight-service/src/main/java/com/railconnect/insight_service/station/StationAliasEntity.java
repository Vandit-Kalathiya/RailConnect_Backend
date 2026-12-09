package com.railconnect.insight_service.station;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * An alternative name for a station code.
 * <p>
 * Passengers type "Bombay Central", "Mumbai Central" or "MMCT" for the same station. Without alias
 * resolution a lookup either fails or — worse — matches a different station, so the alias table is
 * what lets a natural-language query reach the right canonical code.
 * <p>
 * Aliases are matched on a normalised form so lookup does not depend on casing, punctuation or
 * spacing.
 */
@Entity
@Table(name = "station_alias")
@Getter
@Setter
@NoArgsConstructor
public class StationAliasEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id = UUID.randomUUID().toString();

    /** The alias as written by a human, kept for display and audit. */
    @Column(name = "alias", length = 120, nullable = false)
    private String alias;

    @Column(name = "station_code", length = 10, nullable = false)
    private String stationCode;

    /** Lowercased, punctuation-stripped form used for matching. */
    @Column(name = "alias_normalized", length = 120, nullable = false)
    private String aliasNormalized;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public StationAliasEntity(String alias, String stationCode) {
        this.id = UUID.randomUUID().toString();
        this.alias = alias;
        this.stationCode = stationCode;
        this.aliasNormalized = normalize(alias);
        this.createdAt = Instant.now();
    }

    /**
     * Normalises an alias for matching.
     * <p>
     * Strips everything that is not a letter or digit and lowercases the result, so "Mumbai Central",
     * "mumbai-central" and "MUMBAI  CENTRAL" all resolve identically.
     */
    public static String normalize(String value) {
        if (value == null) {
            return null;
        }
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
