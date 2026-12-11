package com.railconnect.user_service.event;

import com.railconnect.common.event.user.UserDeletedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/**
 * Polls {@code user_deletion_outbox} populated by the PostgreSQL {@code trg_users_after_delete}
 * trigger so both direct DB deletes and API deletes reliably publish {@code UserDeleted}
 * to {@code user.events}.
 */
@Component
public class UserDeletionOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(UserDeletionOutboxRelay.class);
    private static final int BATCH_SIZE = 50;

    private final JdbcTemplate jdbcTemplate;
    private final UserEventPublisher userEventPublisher;

    public UserDeletionOutboxRelay(JdbcTemplate jdbcTemplate, UserEventPublisher userEventPublisher) {
        this.jdbcTemplate = jdbcTemplate;
        this.userEventPublisher = userEventPublisher;
    }

    @Scheduled(fixedDelayString = "${railconnect.user-deletion.outbox-poll-ms:5000}")
    @Transactional
    public void relayPendingDeletions() {
        List<OutboxRow> rows;
        try {
            rows = jdbcTemplate.query(
                    "SELECT id, user_id, email, deleted_at FROM user_deletion_outbox " +
                            "WHERE processed = FALSE ORDER BY deleted_at ASC LIMIT ? FOR UPDATE SKIP LOCKED",
                    (rs, rowNum) -> {
                        Timestamp ts = rs.getTimestamp("deleted_at");
                        return new OutboxRow(
                                rs.getString("id"),
                                rs.getString("user_id"),
                                rs.getString("email"),
                                ts != null ? ts.toInstant() : Instant.now()
                        );
                    },
                    BATCH_SIZE
            );
        } catch (Exception ex) {
            // In H2 test profiles where Flyway is disabled, the outbox table may not exist.
            log.debug("Skipping user deletion outbox poll: {}", ex.getMessage());
            return;
        }

        for (OutboxRow row : rows) {
            userEventPublisher.publishUserDeleted(
                    row.userId(),
                    new UserDeletedEvent(row.userId(), row.email(), row.deletedAt())
            );
            jdbcTemplate.update(
                    "UPDATE user_deletion_outbox SET processed = TRUE, processed_at = CURRENT_TIMESTAMP WHERE id = ?",
                    row.id()
            );
        }

        if (!rows.isEmpty()) {
            log.info("Relayed {} user deletion outbox event(s) to Kafka", rows.size());
        }
    }

    public record OutboxRow(String id, String userId, String email, Instant deletedAt) {
    }
}
