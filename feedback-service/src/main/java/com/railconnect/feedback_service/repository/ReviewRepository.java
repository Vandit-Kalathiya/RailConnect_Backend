package com.railconnect.feedback_service.repository;

import com.railconnect.feedback_service.entity.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReviewRepository extends JpaRepository<Review, String> {
    Page<Review> findByTrainIdAndModerationStatus(String trainId, String moderationStatus, Pageable pageable);
    List<Review> findByTrainIdAndModerationStatus(String trainId, String moderationStatus);
    Page<Review> findByUserId(String userId, Pageable pageable);

    @Modifying
    @Query("DELETE FROM Review r WHERE r.userId = :userId")
    int deleteAllByUserId(@Param("userId") String userId);
}
