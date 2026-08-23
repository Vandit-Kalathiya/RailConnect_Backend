# 11 · Event Architecture (Kafka)

> ♻️ Kafka is already the event backbone in RailConnect. This extends existing conventions — it does not introduce a second messaging system.


## Candidate topics

`train.lifecycle.events` · `train.position.events` · `train.delay.events` · `train.dispatch.events` · `track.occupancy.events` · `station.events` · `platform.events` · `simulation.events` · `simulation.audit.events`

> ⚖️ Don't create more topics than this without a concrete reason — each one needs a justified partition key, ordering requirement, retention policy, and consumer group, not just a name that sounds tidy.


## Ordering & partitioning

Partition key = `trainId` for train-lifecycle/position/delay events, so all events for one train stay strictly ordered. For infrastructure resources, partition by `trackSectionId`, `stationId`, or `junctionId` respectively — same principle, different aggregate.


## Idempotency

Every consumer tolerates duplicates using `eventId, aggregateId, eventVersion, occurredAt`. A duplicate `TrainDeparted` must never depart the train twice — this is checked with the same idempotent-consumer discipline the rest of RailConnect already uses.


## Event catalog

<details><summary>Full event name list (click to expand)</summary>

    TrainScheduled · TrainReady · TrainDeparted · TrainEnteredSection · TrainApproachingStation · TrainArrived · TrainDwelling · TrainDepartedStation · TrainDelayed · TrainHeld · TrainReleased · TrainSidelined · TrainPriorityChanged · PlatformAssigned · PlatformChanged · TrackOccupied · TrackReleased · JunctionReserved · JunctionReleased · TrainCompleted


</details>


## Envelope shape (matches platform convention)

```json
{
  "eventId": "uuid",
  "eventType": "TrainDelayed",
  "simulationId": "uuid",
  "aggregateId": "trainOperationId",
  "version": 1,
  "occurredAt": "2026-09-19T10:15:09Z",
  "payload": { }
}
```


## Event sourcing — evaluated, not defaulted to

> 🧭 **Recommendation:** PostgreSQL state + Kafka event log + periodic snapshots (see 07) is sufficient for this scope. Full event sourcing (rebuilding all state purely by replaying every event from zero) adds real complexity that isn't justified unless replay-from-genesis becomes a hard product requirement rather than a debugging nicety.

