package com.railconnect.insight_service.disruption;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * The assessment of whether one booking is affected by a disruption case.
 * <p>
 * Records the {@code ruleVersion} that produced it, so a decision can be re-evaluated when the rules
 * change rather than being silently stale, and the {@code evidenceRefs} so a decision is explainable
 * after the fact.
 */
@Entity
@Table(name = "impact_assessment")
@Getter
@Setter
@NoArgsConstructor
public class ImpactAssessmentEntity {

    @Id
    @Column(name = "id", length = 36, nullable = false)
    private String id = UUID.randomUUID().toString();

    @Column(name = "case_id", length = 36, nullable = false)
    private String caseId;

    @Column(name = "journey_id", length = 36)
    private String journeyId;

    @Column(name = "user_id", length = 36)
    private String userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "impact", length = 20, nullable = false)
    private ImpactLevel impact;

    @Column(name = "reason", length = 200)
    private String reason;

    @Column(name = "rule_version", length = 40, nullable = false)
    private String ruleVersion;

    /** JSON array of the evidence used, so the decision is explainable later. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_refs", columnDefinition = "jsonb")
    private String evidenceRefs;

    /** Whether the underlying source was fresh when this assessment was made. */
    @Column(name = "source_freshness", length = 20)
    private String sourceFreshness;

    @Column(name = "assessed_at", nullable = false)
    private Instant assessedAt = Instant.now();
}
