package com.railconnect.insight_service.event.replay;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReplayJobRepository extends JpaRepository<ReplayJobEntity, String> {

    /** Replay history, newest first, so an operator can see what was replayed and by whom. */
    List<ReplayJobEntity> findAllByOrderByStartedAtDesc(Pageable pageable);

    List<ReplayJobEntity> findByRequestedByOrderByStartedAtDesc(String requestedBy, Pageable pageable);
}
