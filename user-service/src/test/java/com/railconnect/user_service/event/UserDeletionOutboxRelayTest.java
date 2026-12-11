package com.railconnect.user_service.event;

import com.railconnect.common.event.user.UserDeletedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserDeletionOutboxRelayTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private UserEventPublisher userEventPublisher;

    @InjectMocks
    private UserDeletionOutboxRelay relay;

    @Test
    @SuppressWarnings("unchecked")
    void shouldPublishPendingOutboxRowsAndMarkProcessed() {
        Instant deletedAt = Instant.now();
        var row = new UserDeletionOutboxRelay.OutboxRow("outbox-1", "user-99", "deleted@railconnect.com", deletedAt);

        when(jdbcTemplate.query(anyString(), any(RowMapper.class), anyInt())).thenReturn(List.of(row));

        relay.relayPendingDeletions();

        ArgumentCaptor<UserDeletedEvent> eventCaptor = ArgumentCaptor.forClass(UserDeletedEvent.class);
        verify(userEventPublisher, times(1)).publishUserDeleted(eq("user-99"), eventCaptor.capture());
        assertEquals("user-99", eventCaptor.getValue().getUserId());
        assertEquals("deleted@railconnect.com", eventCaptor.getValue().getEmail());
        assertEquals(deletedAt, eventCaptor.getValue().getDeletedAt());

        verify(jdbcTemplate, times(1)).update(anyString(), eq("outbox-1"));
    }
}
