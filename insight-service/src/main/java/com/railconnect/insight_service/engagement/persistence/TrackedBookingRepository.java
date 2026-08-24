package com.railconnect.insight_service.engagement.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface TrackedBookingRepository extends JpaRepository<TrackedBookingEntity, String> {

    Optional<TrackedBookingEntity> findByUserIdAndTrainNumberAndReviewedFalse(String userId, String trainNumber);

    List<TrackedBookingEntity> findByReviewedFalseAndReviewNudgeSentFalseAndTravelDateLessThanEqual(LocalDate cutoffDate);
}
