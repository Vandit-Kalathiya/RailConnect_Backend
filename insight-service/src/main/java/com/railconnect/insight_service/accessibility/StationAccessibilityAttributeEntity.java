package com.railconnect.insight_service.accessibility;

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

/**
 * A verified station accessibility attribute.
 * <p>
 * Carries its own provenance and validity window, for the same reason as a station facility: an
 * unverified or expired attribute must not be presented as fact. A row past {@code validTo} is
 * treated as absent data by the evaluator, which yields {@code UNKNOWN} rather than {@code PASS}.
 */
@Entity
@Table(name = "station_accessibility_attribute")
@Getter
@Setter
@NoArgsConstructor
public class StationAccessibilityAttributeEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id = java.util.UUID.randomUUID().toString();

    @Column(name = "station_code", length = 10, nullable = false)
    private String stationCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "attribute", length = 40, nullable = false)
    private StationAccessibilityAttribute attribute;

    /** PRESENT or ABSENT. There is no "UNKNOWN" value: unknown is the absence of a row. */
    @Column(name = "availability", length = 20, nullable = false)
    private String availability;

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

    /** Whether the source asserts the provision is present. */
    public boolean isPresent() {
        return "PRESENT".equalsIgnoreCase(availability);
    }

    /**
     * Whether this record is still current at {@code now}.
     * <p>
     * An expired record is treated as no data at all, not as a stale finding: a lift removed two
     * years ago must not still read as present.
     */
    public boolean isCurrentAt(Instant now) {
        if (validFrom != null && validFrom.isAfter(now)) {
            return false;
        }
        return validTo == null || !validTo.isBefore(now);
    }
}
