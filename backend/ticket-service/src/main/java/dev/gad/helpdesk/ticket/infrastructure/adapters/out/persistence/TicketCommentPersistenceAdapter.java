package dev.gad.helpdesk.ticket.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.ticket.application.dto.CommentReservation;
import dev.gad.helpdesk.ticket.application.port.out.TicketCommentPort;
import dev.gad.helpdesk.ticket.domain.models.CommentVisibility;
import dev.gad.helpdesk.ticket.domain.models.TicketComment;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;
import dev.gad.helpdesk.ticket.domain.models.TicketLifecycle;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class TicketCommentPersistenceAdapter implements TicketCommentPort {
    private static final String OPERATION = "ADD_COMMENT";
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public TicketCommentPersistenceAdapter(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public Optional<TicketLifecycle> lockTicket(UUID ticketId) {
        return jdbc.query("""
                SELECT id, status, requester_id, assignee_id, resolved_at, version
                FROM ticket WHERE id = ? FOR UPDATE
                """, (rs, row) -> {
            Timestamp resolved = rs.getTimestamp("resolved_at");
            return new TicketLifecycle(rs.getObject("id", UUID.class),
                    TicketStatus.valueOf(rs.getString("status")),
                    rs.getObject("requester_id", UUID.class),
                    rs.getObject("assignee_id", UUID.class),
                    resolved == null ? null : resolved.toInstant(), rs.getLong("version"));
        }, ticketId).stream().findFirst();
    }

    @Override
    public CommentReservation reserve(UUID actorId, String key, String requestHash) {
        int inserted = jdbc.update("""
                INSERT INTO idempotency_request (id, user_id, operation, request_key, request_hash, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (user_id, operation, request_key) DO NOTHING
                """, UUID.randomUUID(), actorId, OPERATION, key, requestHash, Timestamp.from(Instant.now()));
        return jdbc.queryForObject("""
                SELECT request_hash, response_body FROM idempotency_request
                WHERE user_id = ? AND operation = ? AND request_key = ? FOR UPDATE
                """, (rs, row) -> {
            String body = rs.getString("response_body");
            return new CommentReservation(inserted == 1, rs.getString("request_hash"),
                    body == null ? null : json.readValue(body, TicketComment.class));
        }, actorId, OPERATION, key);
    }

    @Override
    public void save(TicketComment comment, TicketLifecycle ticket, boolean firstResponse, List<UUID> recipients) {
        jdbc.update("""
                INSERT INTO ticket_comment (id, ticket_id, author_id, body, visibility, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, comment.id(), comment.ticketId(), comment.authorId(), comment.body(),
                comment.visibility().name(), Timestamp.from(comment.createdAt()));
        boolean recordedFirstResponse = firstResponse && jdbc.update(
                "UPDATE ticket SET first_responded_at = ? WHERE id = ? AND first_responded_at IS NULL",
                Timestamp.from(comment.createdAt()), ticket.id()) == 1;
        TicketHistory history = TicketHistory.commentAdded(comment, recordedFirstResponse);
        jdbc.update("""
                INSERT INTO ticket_history (id, ticket_id, actor_id, action, old_value, new_value, reason, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, history.id(), history.ticketId(), history.actorId(), history.action(),
                history.oldValue(), history.newValue(), history.reason(), Timestamp.from(history.createdAt()));
        if (comment.visibility() == CommentVisibility.PUBLIC) {
            UUID eventId = UUID.randomUUID();
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("eventId", eventId);
            payload.put("schemaVersion", 1);
            payload.put("eventType", "PublicCommentAdded");
            payload.put("occurredAt", comment.createdAt());
            payload.put("ticketId", ticket.id());
            payload.put("actorUserId", comment.authorId());
            payload.put("recipientUserIds", recipients);
            payload.put("data", Map.of("commentId", comment.id()));
            jdbc.update("""
                    INSERT INTO outbox_event (id, ticket_id, event_type, payload, created_at)
                    VALUES (?, ?, 'PublicCommentAdded', ?::jsonb, ?)
                    """, eventId, ticket.id(), json.writeValueAsString(payload), Timestamp.from(comment.createdAt()));
        }
    }

    @Override
    public void complete(UUID actorId, String key, TicketComment comment) {
        int updated = jdbc.update("""
                UPDATE idempotency_request SET response_body = ?::jsonb
                WHERE user_id = ? AND operation = ? AND request_key = ?
                """, json.writeValueAsString(comment), actorId, OPERATION, key);
        if (updated != 1) throw new IllegalStateException("Reserva de comentario no completada");
    }
}
