# User Activity Tracking & Recommendation Trigger Engine (`engagement/` module)

Implements the architecture documented in Notion ("RailConnect — User Activity Tracking &
Recommendation Trigger Engine", pages 01-16). This module lives inside `insight-service` per
page 02's placement decision - it extends Insight Service's existing recommendation/analytics
ownership rather than introducing a new service.

## Golden architectural rule (preserved)

```
Kafka / Activity -> Normalization -> Aggregation -> Trigger -> Candidate Generation
   -> Ranking -> Preference Filter -> Frequency Cap -> Delivery -> Feedback -> Future Ranking
```

Each stage is a separate package with a narrow, testable responsibility - no giant
`RecommendationService` collapsing all of it together.

```
engagement/
├── activity/        ActivityEvent (canonical model), ActivityNormalizer, ActivityEventListener,
│                    ActivityPipeline (shared orchestration), IdempotencyGuard, BookingJourneyTracker
├── aggregation/      ActivityAggregator (Redis feature store), UserActivityContext
├── trigger/          RecommendationTrigger (registry contract) + 5 concrete triggers +
│                     PostJourneyReviewSweepScheduler
├── recommendation/   RecommendationCandidate/CandidateGenerator (x5), RankingStrategy (x3),
│                     RecommendationEngine (deterministic scoring)
├── delivery/         DeliveryGate, FrequencyCapStore, UserServiceClient, NotificationPreferences,
│                     RecommendationDeliveryService, Channel/SuppressionReason
├── feedback/         FeedbackTracker, ExperimentAssignmentService
├── persistence/       JPA entities + repositories (TriggerFiring, Recommendation, FeedbackEvent,
│                     ExperimentAssignment, TrackedBooking)
├── config/           EngagementProperties (feature flags/thresholds), RankingWeightsConfig
├── observability/    EngagementMetrics (Micrometer)
└── api/              EngagementController (/api/v1/recommendations/*)
```

## End-to-end flow (flagship delay scenario, page 03/06)

```
simulation-service (real topic: simulation.delay.event, not the doc's illustrative
"train.delay.events" name - see DomainEventNormalizer)
        |
        v
ActivityEventListener (@KafkaListener: booking.events, payment.events, inventory.events,
                        review.events, simulation.delay.event, simulation.train.state)
        | IdempotencyGuard.markIfNotProcessed(eventId)  -- Redis SETNX, dedupe at-least-once redelivery
        v
DomainEventNormalizer -> canonical ActivityEvent
        v
ActivityPipeline.process(event)
        | ActivityAggregator.onActivityEvent -- updates Redis: activity:{userId} (rolling window),
        |                                       active-bookings:{userId}, train-bookings:{trainNumber}
        v
RecommendationTriggerEngine.evaluate(event)
        | fans out to every user in train-bookings:{trainNumber} when the event itself has no
        | userId (delay events aren't user-scoped) - see class javadoc for why this extension
        | over the documented pseudocode was necessary
        v
DelayImpactTrigger.matches()/buildMatch() -> TriggerMatch (pure function, no side effects)
        v
RecommendationEngine.generate(match)
        | DelayImpactCandidateGenerator: real delay notice + real alternate trains
        |   (via train-catalog-service, never invented)
        | scored by RelevanceRankingStrategy + UrgencyRankingStrategy + HistoricalFeedbackRankingStrategy
        | -- deterministic weighted sum, NO AI/LLM anywhere in this decision (07 §22)
        v
DeliveryGate.evaluate(ranked)
        | UserServiceClient.preferencesFor(userId) -- fails closed, TIME_SENSITIVE exempted with
        |   cached/default preferences if User Service is down
        | duplicate check (RecommendationRepository, dedup window)
        | FrequencyCapStore.incrementAndCheckExceedsCap -- atomic Redis INCR, TIME_SENSITIVE never capped
        v
RecommendationDeliveryService.persistAndDeliver
        | persists RecommendationEntity (APPROVED/SUPPRESSED + score breakdown, always - even suppressions)
        | publishes InsightEventPayload -> Kafka insight.events (existing InsightEventPublisher)
        v
notification-service (EXISTING, unmodified) - NotificationKafkaConsumer.handleInsightEvents
        | already routes userId != null -> /user/queue/insights (private), else /topic/insights (broadcast)
        v
Frontend (WebSocket, already wired) / GET /api/v1/recommendations/me (catch-up feed)
        v
User interacts -> POST /api/v1/recommendations/{id}/impression|click|dismiss
        v
FeedbackTracker persists FeedbackEvent -> read back by HistoricalFeedbackRankingStrategy
   the next time this user/candidateType combination is ranked (closed loop, 09)
```

## Why insight-service has no WebSocket server of its own

`notification-service` already owns real-time push (`RealtimePushService`,
`NotificationKafkaConsumer.handleInsightEvents` consuming `insight.events` and forwarding to
`/user/queue/insights` / `/topic/insights`). Building a second WebSocket/STOMP stack inside
`insight-service` would duplicate infrastructure Notification Service already owns (page 02: "Do
not turn the recommendation engine into... another Notification Service"). Delivery here is
therefore just publishing an `InsightEventPayload` on the existing topic - nothing more.

## The 5 concrete triggers (page 06)

| Trigger | Fires on | Severity | Cap |
|---|---|---|---|
| `DelayImpactTrigger` | `TrainDelayed` (normalized from `simulation.delay.event`/`simulation.train.state`) | TIME_SENSITIVE | never capped |
| `WaitlistPromotionTrigger` | `RACPromoted`/`WaitlistPromoted` | TIME_SENSITIVE | never capped |
| `AbandonedSeatHoldTrigger` | `SeatReleased` with a `status`/`releaseReason` indicating expiry | STANDARD | 1/category/day |
| `PostCancellationRebookTrigger` | `BookingCancelled` (non-operational) | STANDARD | 1/category/day |
| `PostJourneyReviewTrigger` | internal `JourneyCompletedWithoutReview` (synthesized by `PostJourneyReviewSweepScheduler`, hourly) | LOW_URGENCY | 2/week |

Every trigger is a `@Component` implementing `RecommendationTrigger` - Spring autowires the list
in `RecommendationTriggerEngine`; adding a sixth trigger requires zero changes to the engine
itself (page 06's extensibility contract, verified by the fact none of the 5 triggers above
required engine changes to add).

### Documented gaps that were NOT built around (page 04)

`TrainSearched` and `FareChanged` events don't exist anywhere in this codebase today (no service
publishes them). Per page 04's explicit guidance, the corresponding `SearchAbandonmentTrigger`/
`PriceDropTrigger` were **not** implemented with an invented proxy signal - they remain a
one-class extension point for whenever those upstream events exist.

## Resolved ambiguities (documented, not silently assumed)

1. **Join key for "is this user affected by this delay":** the doc's `active-bookings:{userId}`
   illustration says "trainOperationId", but booking events and delay events only share
   `trainNumber` in this codebase (simulation's internal `trainOperationId` never reaches
   booking-service). `trainNumber` is used as the join key throughout (`ActivityAggregator`).
2. **Fan-out for non-user-scoped events:** a delay event has no `userId`; `RecommendationTriggerEngine`
   fans out across a necessary reverse index (`train-bookings:{trainNumber}`) not explicitly
   in the documented Redis key list, but required for `DelayImpactTrigger` to function at all.
3. **`AbandonedSeatHoldTrigger`'s expiry-vs-cancellation signal:** the exact field
   train-catalog-service uses was not verified; the trigger looks for a `status`/`releaseReason`
   value indicating expiry and conservatively does **not** match when that field is absent.
4. **`PostCancellationRebookTrigger`'s "non-operational" condition:** today every
   `BookingCancelled` event is voluntary (no operational-cancellation flow exists in
   booking-service), so this trigger effectively always matches on `BookingCancelled`, honouring
   an optional `cancellationReason` field for forward-compatibility.
5. **`PostJourneyReviewTrigger` can't attach to a single incoming event** (it's a time-elapsed
   condition) - a minimal `tracked_bookings` table + hourly `PostJourneyReviewSweepScheduler`
   synthesizes an internal `ActivityEvent` that flows through the exact same pipeline, rather
   than special-casing the engine.
6. **User Service's actual preferences endpoint contract** and **review-service's actual
   `ReviewSubmitted` payload shape** were not verified in this pass (out of scope to audit those
   services here) - both are read defensively with documented fallback behaviour.
7. **Notification delivery for non-in-app channels** (PUSH/EMAIL/SMS): only the in-app
   (`insight.events` -> notification-service's existing WebSocket push) path is genuinely wired
   end-to-end today; `Channel`/`DeliveryDecision` still model the other channels for future
   extensibility, but no confirmed Notification Service contract exists for them yet.

## Idempotency & concurrency

* **Idempotency**: `IdempotencyGuard` (`Redis SETNX`) rejects reprocessing the same Kafka
  `eventId` (or `topic:partition:offset` for the simulation platform's un-enveloped events).
* **Frequency cap**: `FrequencyCapStore.incrementAndCheckExceedsCap` is a single atomic Redis
  `INCR` - never a separate GET-then-check-then-increment, so it stays correct across
  horizontally-scaled instances.
* **Duplicate feedback**: rejected at the database level (`UNIQUE(recommendation_id, type)`),
  not a racy check-then-insert.
* **Per-trigger isolation**: `RecommendationTriggerEngine` and `ActivityPipeline` both catch and
  log per-trigger/per-match, so one misbehaving trigger never blocks the others.

## What is deliberately NOT AI

Per page 22/07's explicit requirement, `RecommendationEngine`'s ranking is 100% deterministic
weighted scoring - reproducible, explainable, and testable without any network/LLM call. AI is
used, when enabled, only in `RealtimeRecommendationService`-equivalent message phrasing... this
module does not currently generate AI-phrased text for triggers at all (every candidate's
title/body is templated from real data) - a deliberate scope decision favouring the "no fake AI
fallback" and "AI failure must not destroy the engine" principles over adding an LLM call to a
path that works correctly without one. This is a stricter interpretation of the source
documentation's "AI enhancement" language, not a limitation of the architecture: the
`AiChatService` from the rest of `insight-service` (`AI_ARCHITECTURE.md`) is a legitimate
extension point per-candidate if desired.

## Testing

* Trigger unit tests (`engagement/trigger/*Test`): boundary conditions, missing context,
  idempotent `matches()` (13/84).
* `RecommendationEngineTest`: deterministic ranking, `RankedRecommendation.none()`, disabled-ranking fallback (85).
* `EngagementDelayScenarioIntegrationTest`: the documented true end-to-end pipeline test (91) -
  real embedded Kafka + a real Testcontainers Redis, publishing a real `BookingConfirmed` then a
  real `TrainDelayed`-shaped event and asserting the resulting durable, `APPROVED`
  `RecommendationEntity`.

See `END_TO_END_TESTING_GUIDE.md` for manual verification steps (publishing events via
`kafka-console-producer`, checking the resulting rows/Kafka events).
