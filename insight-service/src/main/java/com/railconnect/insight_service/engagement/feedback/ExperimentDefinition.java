package com.railconnect.insight_service.engagement.feedback;

import java.util.List;

/** A registered experiment: a fixed, ordered list of variants, bucketed by percentage of the 0-99 hash space. */
public record ExperimentDefinition(String experimentId, List<ExperimentVariant> variants) {

    public ExperimentVariant variantForBucket(int bucket) {
        int share = 100 / variants.size();
        int index = Math.min(bucket / share, variants.size() - 1);
        return variants.get(index);
    }
}
