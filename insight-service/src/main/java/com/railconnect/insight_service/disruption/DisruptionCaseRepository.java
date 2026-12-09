package com.railconnect.insight_service.disruption;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface DisruptionCaseRepository extends JpaRepository<DisruptionCaseEntity, String> {

    /** Deduplication lookup: the same observation of the same source event. */
    Optional<DisruptionCaseEntity> findBySourceEventIdAndPayloadHashAndObservedAt(
            String sourceEventId, String payloadHash, java.time.Instant observedAt);

    /** Open cases for a train on a service date. */
    List<DisruptionCaseEntity> findByTrainNumberAndJourneyDateAndStatusIn(
            String trainNumber, LocalDate journeyDate, List<DisruptionStatus> statuses);

    List<DisruptionCaseEntity> findByTrainNumberOrderByObservedAtDesc(String trainNumber);

    List<DisruptionCaseEntity> findByStatusOrderByCreatedAtDesc(DisruptionStatus status);
}
