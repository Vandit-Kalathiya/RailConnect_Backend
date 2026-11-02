package com.railconnect.notification_service.repository;

import com.railconnect.notification_service.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, String> {
    Page<Notification> findByUserIdOrderByCreatedAtDesc(String userId, Pageable pageable);

    long countByUserIdAndIsReadFalse(String userId);

    java.util.Optional<Notification> findFirstByUserIdAndSubjectOrderByCreatedAtDesc(String userId, String subject);

    boolean existsByUserIdAndSubject(String userId, String subject);

    /**
     * Gap-recovery query for the real-time client: everything created after the client's last
     * known timestamp, oldest first so the client can replay in order.
     *
     * <p>The {@code Pageable} argument bounds the result set. An unbounded "give me everything
     * since last week" query is a trivial way for a reconnecting client to pull a user's entire
     * history into memory, so callers must always cap the limit.
     */
    @Query("SELECT n FROM Notification n WHERE n.userId = :userId AND n.createdAt > :since ORDER BY n.createdAt ASC")
    List<Notification> findSince(@Param("userId") String userId,
                                 @Param("since") Instant since,
                                 Pageable pageable);

    @Modifying
    @Query("UPDATE Notification n SET n.isRead = true WHERE n.userId = :userId AND n.isRead = false")
    int markAllAsReadByUserId(@Param("userId") String userId);

    @Modifying
    @Query("DELETE FROM Notification n WHERE n.userId = :userId AND n.isRead = true")
    int deleteReadNotificationsByUserId(@Param("userId") String userId);

    @Modifying
    @Query("DELETE FROM Notification n WHERE n.userId = :userId")
    int deleteAllByUserId(@Param("userId") String userId);
}
