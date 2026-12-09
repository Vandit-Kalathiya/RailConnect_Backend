package com.railconnect.insight_service.engagement;

import com.railconnect.insight_service.engagement.persistence.RecommendationEntity;
import com.railconnect.insight_service.engagement.persistence.RecommendationRepository;
import com.railconnect.insight_service.engagement.recommendation.RecommendationStatus;
import com.railconnect.insight_service.engagement.trigger.TriggerType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The documented true end-to-end pipeline test (91): a real {@code BookingConfirmed} event
 * establishes the active-booking index, then a real {@code TrainDelayed}-shaped event flows
 * through Kafka -&gt; ingestion -&gt; normalization -&gt; aggregation -&gt; {@code DelayImpactTrigger} -&gt;
 * candidate generation -&gt; ranking -&gt; delivery gate -&gt; persistence, and the resulting durable
 * {@link RecommendationEntity} is asserted end to end. Uses embedded Kafka (matching this
 * codebase's existing test conventions) and a real Testcontainers Redis (the aggregation/
 * frequency-cap/idempotency store cannot be faithfully substituted).
 */
@SpringBootTest
@ActiveProfiles("test")
// The "test" profile disables Kafka listener auto-startup so the plain context-load smoke test
// doesn't need a real broker - this test deliberately re-enables it since it needs the real
// ActivityEventListener consuming from the embedded broker below.
@TestPropertySource(properties = "spring.kafka.listener.auto-startup=true")
@EmbeddedKafka(partitions = 1, topics = {"booking.events", "simulation.delay.event"})
@Testcontainers
class EngagementDelayScenarioIntegrationTest {

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @Autowired
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Autowired
    private RecommendationRepository recommendationRepository;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Autowired
    private org.springframework.data.redis.core.StringRedisTemplate redisTemplate;

    /**
     * Starts each run from a clean inbox.
     * <p>
     * This test deliberately reuses fixed event ids ("evt-booking-1") to simulate one scenario. The
     * durable inbox correctly treats a repeated event id as already processed, so without this the
     * second run in the same JVM would skip the booking event and the scenario would never run. A
     * real producer emits a fresh id per event, so this is a fixture concern, not a production one.
     */
    @org.junit.jupiter.api.BeforeEach
    void clearInbox() {
        jdbcTemplate.update("DELETE FROM processed_event");
        seedUserPreferences();
    }

    /**
     * Seeds the last-known-good preference cache for the scenario user.
     * <p>
     * {@code DeliveryGate} resolves preferences from user-service, then from this cache, and fails
     * closed if neither is available. That ordering is deliberate: delivery must not proceed on an
     * <em>assumed</em> opt-in, because a user who disabled notifications would then receive them
     * anyway — precisely during the outage most likely to generate urgent traffic.
     * <p>
     * No user-service runs in this test, so without a cached entry the gate correctly suppresses
     * everything. Seeding the cache reproduces what a real deployment has (the user's actual stored
     * choice) rather than weakening the fail-closed behaviour to make the test pass.
     */
    private void seedUserPreferences() {
        String userId = "user-e2e-1";
        String json = """
                {"recommendationsEnabled":true,"optedOutCategories":[],"preferredChannel":"IN_APP",\
                "pushEnabled":true,"emailEnabled":true,"smsEnabled":false}""";
        redisTemplate.opsForValue().set("engagement:user-prefs-cache:" + userId, json,
                java.time.Duration.ofHours(6));
    }

    @Test
    void delayEventProducesApprovedRecommendation_forBookedUser() throws InterruptedException {
        String userId = "user-e2e-1";
        String trainNumber = "12951-E2E";

        Map<String, Object> bookingEnvelope = Map.of(
                "eventId", "evt-booking-1", "eventType", "BookingConfirmed", "eventVersion", "1.0",
                "occurredAt", Instant.now().toString(), "source", "booking-service",
                "payload", Map.of("pnr", "PNR-E2E-1", "userId", userId, "trainNumber", trainNumber));
        kafkaTemplate.send("booking.events", userId, bookingEnvelope);
        Thread.sleep(3000); // allow the booking event to be normalized/aggregated (active-bookings index populated)

        Map<String, Object> delayEvent = Map.of("trainNumber", trainNumber, "trainOperationId", "op-e2e-1", "delayMinutes", 25);
        kafkaTemplate.send("simulation.delay.event", trainNumber, delayEvent);

        List<RecommendationEntity> approved = pollForApprovedRecommendation(userId, 20);

        assertFalse(approved.isEmpty(), "Expected at least one approved recommendation for the delayed, booked user");
        assertEquals(TriggerType.DELAY_IMPACT, approved.get(0).getCategory());
    }

    private List<RecommendationEntity> pollForApprovedRecommendation(String userId, int timeoutSeconds) throws InterruptedException {
        for (int i = 0; i < timeoutSeconds * 2; i++) {
            Page<RecommendationEntity> page = recommendationRepository.findByUserIdAndStatusOrderByCreatedAtDesc(
                    userId, RecommendationStatus.APPROVED, PageRequest.of(0, 10));
            if (!page.isEmpty()) {
                return page.getContent();
            }
            Thread.sleep(500);
        }
        return List.of();
    }
}
