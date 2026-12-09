package com.railconnect.insight_service.station;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * One verified facility fact for a station.
 * <p>
 * Carries its own provenance ({@code source}, {@code owner}, {@code verifiedAt}) and validity window
 * so a reader can judge whether to trust it. A row past {@code validTo} is reported {@code STALE}
 * rather than silently treated as current — the blueprint's rule that a stale reading presented as
 * live is worse than no reading at all.
 */
@Entity
@Table(name = "station_facility")
@Getter
@Setter
@NoArgsConstructor
public class StationFacilityEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id = UUID.randomUUID().toString();

    @Column(name = "station_code", length = 10, nullable = false)
    private String stationCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", length = 40, nullable = false)
    private FacilityCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private FactStatus status;

    @Column(name = "detail", length = 500)
    private String detail;

    @Column(name = "source", length = 80, nullable = false)
    private String source;

    @Column(name = "owner", length = 80)
    private String owner;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "valid_from")
    private Instant validFrom;

    @Column(name = "valid_to")
    private Instant validTo;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    /**
     * @return true when this fact's validity window has passed at {@code now}.
     *         A row with no {@code validTo} never expires.
     */
    public boolean isExpiredAt(Instant now) {
        return validTo != null && validTo.isBefore(now);
    }
}
