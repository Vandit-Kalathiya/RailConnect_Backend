package com.railconnect.insight_service.engagement.feedback;

import com.railconnect.insight_service.engagement.config.EngagementProperties;
import com.railconnect.insight_service.engagement.persistence.ExperimentAssignmentEntity;
import com.railconnect.insight_service.engagement.persistence.ExperimentAssignmentRepository;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;

/**
 * Deterministic hash-based A/B bucketing (09) - the same user always lands in the same variant
 * for a given experiment, persisted so it's reproducible and auditable. No external
 * experimentation platform is required at this scope (09 §deliberately not built).
 */
@Component
public class ExperimentAssignmentService {

    private final ExperimentAssignmentRepository repository;
    private final EngagementProperties properties;
    private final Clock clock;
    private final Map<String, ExperimentDefinition> registry;

    public ExperimentAssignmentService(ExperimentAssignmentRepository repository, EngagementProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
        // Registered here rather than externalized to config: experiment *definitions* (which
        // variants exist) change rarely and deliberately, unlike the tunable weights/thresholds
        // in EngagementProperties/RankingWeightsConfig which are meant to be adjusted without a
        // redeploy.
        this.registry = Map.of(
                "delay-alert-copy-v1", new ExperimentDefinition("delay-alert-copy-v1",
                        java.util.List.of(new ExperimentVariant("control"), new ExperimentVariant("concise"))));
    }

    public Optional<ExperimentVariant> variantFor(String userId, String experimentId) {
        if (!properties.isExperimentsEnabled() || userId == null) {
            return Optional.empty();
        }
        ExperimentDefinition definition = registry.get(experimentId);
        if (definition == null) {
            return Optional.empty();
        }

        return repository.findById(new ExperimentAssignmentEntity.Key(userId, experimentId))
                .map(entity -> new ExperimentVariant(entity.getVariant()))
                .or(() -> {
                    ExperimentVariant variant = definition.variantForBucket(bucketFor(userId, experimentId));
                    repository.save(new ExperimentAssignmentEntity(userId, experimentId, variant.name(), clock.instant()));
                    return Optional.of(variant);
                });
    }

    private int bucketFor(String userId, String experimentId) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((userId + ":" + experimentId).getBytes(StandardCharsets.UTF_8));
            int unsignedInt = ((hash[0] & 0xFF) << 24) | ((hash[1] & 0xFF) << 16) | ((hash[2] & 0xFF) << 8) | (hash[3] & 0xFF);
            return Math.floorMod(unsignedInt, 100);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 must be available", ex);
        }
    }
}
