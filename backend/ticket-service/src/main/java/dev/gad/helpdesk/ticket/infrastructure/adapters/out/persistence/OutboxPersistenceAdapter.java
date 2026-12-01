package dev.gad.helpdesk.ticket.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.ticket.application.dto.PendingOutboxEvent;
import dev.gad.helpdesk.ticket.application.port.out.OutboxStorePort;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class OutboxPersistenceAdapter implements OutboxStorePort {
    private final JdbcTemplate jdbc;

    public OutboxPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<PendingOutboxEvent> findPending(int limit) {
        return jdbc.query("""
                SELECT id, ticket_id, payload::text AS payload
                FROM outbox_event WHERE published_at IS NULL
                ORDER BY created_at, id LIMIT ?
                """, (rs, row) -> new PendingOutboxEvent(
                rs.getObject("id", UUID.class), rs.getObject("ticket_id", UUID.class),
                rs.getString("payload")), limit);
    }

    @Override
    public void markPublished(UUID eventId, Instant publishedAt) {
        jdbc.update("UPDATE outbox_event SET published_at = ? WHERE id = ? AND published_at IS NULL",
                Timestamp.from(publishedAt), eventId);
    }
}
