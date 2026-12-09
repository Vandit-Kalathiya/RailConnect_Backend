package com.railconnect.insight_service.engagement.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Centralized, typed feature flags and tunables for the {@code engagement} module
 * (User Activity Tracking &amp; Recommendation Trigger Engine - see
 * {@code insight-service/ENGAGEMENT_ARCHITECTURE.md}).
 * <p>
 * Deliberately {@code @ConfigurationProperties} rather than scattered {@code @Value} per the
 * documented discipline (14: feature flags, 15: ranking weight config) - thresholds and kill
 * switches are operational levers, not code.
 */
@Component
@ConfigurationProperties(prefix = "engagement")
public class EngagementProperties {

    /** Global kill switch for activity ingestion/aggregation/triggers. */
    private boolean trackingEnabled = true;

    /** Global kill switch for the deterministic ranking stage - falls back to "first valid candidate" when disabled. */
    private boolean rankingEnabled = true;

    /** Global kill switch for delivery (e.g. during an incident) - recommendations still generated/persisted, never delivered. */
    private boolean deliveryEnabled = true;

    /** Global kill switch for A/B experiment assignment. */
    private boolean experimentsEnabled = true;

    /**
     * Per-trigger-type kill switch, e.g. {@code engagement.trigger.DELAY_IMPACT.enabled=false}.
     * Defaults to enabled if absent.
     * <p>
     * {@code ABANDONED_SEAT_HOLD} defaults to <b>disabled</b>. The trigger requires a
     * {@code SeatReleased} payload whose {@code status}/{@code releaseReason} is {@code EXPIRED} or
     * {@code TIMEOUT}, but train-catalog-service only ever emits {@code RELEASED} (from
     * {@code InventoryServiceImpl}) or {@code USER_RELEASED} (from {@code SeatAllocationFacade}).
     * The condition can therefore never be satisfied, so the trigger is dead code that looks live.
     * <p>
     * Disabling it makes the gap visible and deliberate rather than silently producing nothing.
     * Re-enable once train-catalog-service actually publishes an expiry signal.
     */
    private Map<String, Boolean> trigger = new HashMap<>(Map.of("ABANDONED_SEAT_HOLD", false));

    private final Triggers triggers = new Triggers();
    private final Delivery delivery = new Delivery();
    private final Clients clients = new Clients();

    public boolean isTrackingEnabled() {
        return trackingEnabled;
    }

    public void setTrackingEnabled(boolean trackingEnabled) {
        this.trackingEnabled = trackingEnabled;
    }

    public boolean isRankingEnabled() {
        return rankingEnabled;
    }

    public void setRankingEnabled(boolean rankingEnabled) {
        this.rankingEnabled = rankingEnabled;
    }

    public boolean isDeliveryEnabled() {
        return deliveryEnabled;
    }

    public void setDeliveryEnabled(boolean deliveryEnabled) {
        this.deliveryEnabled = deliveryEnabled;
    }

    public boolean isExperimentsEnabled() {
        return experimentsEnabled;
    }

    public void setExperimentsEnabled(boolean experimentsEnabled) {
        this.experimentsEnabled = experimentsEnabled;
    }

    public Map<String, Boolean> getTrigger() {
        return trigger;
    }

    public void setTrigger(Map<String, Boolean> trigger) {
        this.trigger = trigger;
    }

    public boolean isTriggerEnabled(String triggerType) {
        return trigger.getOrDefault(triggerType, true);
    }

    public Triggers getTriggers() {
        return triggers;
    }

    public Delivery getDelivery() {
        return delivery;
    }

    public Clients getClients() {
        return clients;
    }

    /** Base URLs for sibling services this module calls (read-only preference lookups, notification requests). */
    public static class Clients {
        private String userServiceUrl = "http://localhost:4001";

        public String getUserServiceUrl() {
            return userServiceUrl;
        }

        public void setUserServiceUrl(String userServiceUrl) {
            this.userServiceUrl = userServiceUrl;
        }
    }

    /** Trigger-specific thresholds (06). */
    public static class Triggers {
        private int delayThresholdMinutes = 20;
        private Duration abandonedHoldReengagementWindow = Duration.ofHours(2);
        private Duration postJourneyReviewDelay = Duration.ofHours(24);

        public int getDelayThresholdMinutes() {
            return delayThresholdMinutes;
        }

        public void setDelayThresholdMinutes(int delayThresholdMinutes) {
            this.delayThresholdMinutes = delayThresholdMinutes;
        }

        public Duration getAbandonedHoldReengagementWindow() {
            return abandonedHoldReengagementWindow;
        }

        public void setAbandonedHoldReengagementWindow(Duration abandonedHoldReengagementWindow) {
            this.abandonedHoldReengagementWindow = abandonedHoldReengagementWindow;
        }

        public Duration getPostJourneyReviewDelay() {
            return postJourneyReviewDelay;
        }

        public void setPostJourneyReviewDelay(Duration postJourneyReviewDelay) {
            this.postJourneyReviewDelay = postJourneyReviewDelay;
        }
    }

    /** Delivery/frequency-cap tunables (08). */
    public static class Delivery {
        private int standardCapPerCategoryPerDay = 1;
        private int lowUrgencyCapPerWeek = 2;
        /**
         * Hard quota for time-sensitive notifications.
         * <p>
         * Time-sensitive messages were previously uncapped, which meant a route-wide disruption could
         * send an unbounded number of urgent notifications. Each is individually justified; together
         * they train passengers to ignore the urgent channel, which is the opposite of the intent.
         * The quota is deliberately generous relative to standard so a genuine critical alert still
         * gets through.
         */
        private int urgentCapPerCategoryPerDay = 6;
        /**
         * Window in which a repeat of the same urgent incident is suppressed.
         * <p>
         * Distinct from the daily quota: the quota bounds how many urgent messages a user receives,
         * this bounds how often they are told about the <em>same</em> incident as its details evolve.
         */
        private Duration urgentDedupeWindow = Duration.ofMinutes(30);
        private Duration dedupWindow = Duration.ofHours(6);
        private Duration rollingActivityWindow = Duration.ofHours(24);
        private Duration idempotencyRetention = Duration.ofDays(7);

        public int getUrgentCapPerCategoryPerDay() {
            return urgentCapPerCategoryPerDay;
        }

        public void setUrgentCapPerCategoryPerDay(int urgentCapPerCategoryPerDay) {
            this.urgentCapPerCategoryPerDay = urgentCapPerCategoryPerDay;
        }

        public Duration getUrgentDedupeWindow() {
            return urgentDedupeWindow;
        }

        public void setUrgentDedupeWindow(Duration urgentDedupeWindow) {
            this.urgentDedupeWindow = urgentDedupeWindow;
        }

        public int getStandardCapPerCategoryPerDay() {
            return standardCapPerCategoryPerDay;
        }
        public void setStandardCapPerCategoryPerDay(int standardCapPerCategoryPerDay) {
            this.standardCapPerCategoryPerDay = standardCapPerCategoryPerDay;
        }

        public int getLowUrgencyCapPerWeek() {
            return lowUrgencyCapPerWeek;
        }

        public void setLowUrgencyCapPerWeek(int lowUrgencyCapPerWeek) {
            this.lowUrgencyCapPerWeek = lowUrgencyCapPerWeek;
        }

        public Duration getDedupWindow() {
            return dedupWindow;
        }

        public void setDedupWindow(Duration dedupWindow) {
            this.dedupWindow = dedupWindow;
        }

        public Duration getRollingActivityWindow() {
            return rollingActivityWindow;
        }

        public void setRollingActivityWindow(Duration rollingActivityWindow) {
            this.rollingActivityWindow = rollingActivityWindow;
        }

        public Duration getIdempotencyRetention() {
            return idempotencyRetention;
        }

        public void setIdempotencyRetention(Duration idempotencyRetention) {
            this.idempotencyRetention = idempotencyRetention;
        }
    }
}
