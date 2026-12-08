package com.railconnect.insight_service.engagement.activity;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ConsumedEventFailureRepository extends JpaRepository<ConsumedEventFailureEntity, String> {

    /** Unreplayed failures, newest first, for the operator view. */
    List<ConsumedEventFailureEntity> findByReplayedAtIsNullOrderByCreatedAtDesc(Pageable pageable);

    long countByReplayedAtIsNull();
}
