package com.railconnect.insight_service.engagement.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/** Deterministic A/B experiment assignment (09) - same user always lands in the same variant for a given experiment. */
@Entity
@Table(name = "experiment_assignments")
public class ExperimentAssignmentEntity {

    @Embeddable
    public static class Key implements Serializable {
        @Column(name = "user_id", length = 36, nullable = false)
        private String userId;
        @Column(name = "experiment_id", length = 60, nullable = false)
        private String experimentId;

        protected Key() {
        }

        public Key(String userId, String experimentId) {
            this.userId = userId;
            this.experimentId = experimentId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key key)) return false;
            return Objects.equals(userId, key.userId) && Objects.equals(experimentId, key.experimentId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, experimentId);
        }
    }

    @EmbeddedId
    private Key id;

    @Column(name = "variant", nullable = false, length = 40)
    private String variant;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    protected ExperimentAssignmentEntity() {
    }

    public ExperimentAssignmentEntity(String userId, String experimentId, String variant, Instant assignedAt) {
        this.id = new Key(userId, experimentId);
        this.variant = variant;
        this.assignedAt = assignedAt;
    }

    public String getVariant() {
        return variant;
    }
}
