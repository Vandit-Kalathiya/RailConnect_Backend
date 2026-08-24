package com.railconnect.insight_service.engagement.activity;

import java.util.Optional;

/**
 * Maps a {@link RawDomainEvent} (whatever shape the source service actually publishes) into the
 * canonical {@link ActivityEvent} (04). Returns empty for event types this engine has no use
 * for yet, rather than forcing every raw shape into a meaningless canonical record.
 * <p>
 * A single implementation strategy-dispatches per topic/eventType rather than a large
 * instanceof/if-else chain (09/66) - see {@link DomainEventNormalizer}.
 */
public interface ActivityNormalizer {

    Optional<ActivityEvent> normalize(RawDomainEvent raw);
}
