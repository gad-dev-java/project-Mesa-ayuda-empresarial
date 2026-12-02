package dev.gad.helpdesk.ticket.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.ticket.application.dto.PriorityChangeReservation;
import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.port.out.TicketPriorityPort;
import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;
import dev.gad.helpdesk.ticket.domain.models.TicketPriorityChange;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import tools.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public class TicketPriorityPersistenceAdapter implements TicketPriorityPort {
    private static final String OPERATION = "CHANGE_PRIORITY";
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public TicketPriorityPersistenceAdapter(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public PriorityChangeReservation reserve(UUID actorId, String key, String requestHash) {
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
            return new PriorityChangeReservation(inserted == 1, rs.getString("request_hash"),
                    body == null ? null : json.readValue(body, TicketDetailView.class));
        }, actorId, OPERATION, key);
    }

    @Override
    public Optional<TicketPriorityChange> lockById(UUID ticketId) {
        return jdbc.query("""
                SELECT id, status, priority, version FROM ticket WHERE id = ? FOR UPDATE
                """, (rs, row) -> new TicketPriorityChange(
                rs.getObject("id", UUID.class), TicketStatus.valueOf(rs.getString("status")),
                Priority.valueOf(rs.getString("priority")), rs.getLong("version")), ticketId)
                .stream().findFirst();
    }

    @Override
    public void save(TicketPriorityChange before, TicketPriorityChange after, TicketHistory history) {
        int updated = jdbc.update("""
                UPDATE ticket SET priority = ?, version = version + 1
                WHERE id = ? AND version = ? AND status <> 'CLOSED'
                """, after.priority().name(), before.ticketId(), before.version());
        if (updated != 1) {
            throw TicketFailure.priorityConflict();
        }
        jdbc.update("""
                INSERT INTO ticket_history
                    (id, ticket_id, actor_id, action, old_value, new_value, reason, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, history.id(), history.ticketId(), history.actorId(), history.action(),
                history.oldValue(), history.newValue(), history.reason(), Timestamp.from(history.createdAt()));
    }

    @Override
    public void complete(UUID actorId, String key, TicketDetailView result) {
        int updated = jdbc.update("""
                UPDATE idempotency_request SET response_body = ?::jsonb
                WHERE user_id = ? AND operation = ? AND request_key = ?
                """, json.writeValueAsString(result), actorId, OPERATION, key);
        if (updated != 1) {
            throw new IllegalStateException("No se pudo completar la reserva del cambio de prioridad");
        }
    }
}
