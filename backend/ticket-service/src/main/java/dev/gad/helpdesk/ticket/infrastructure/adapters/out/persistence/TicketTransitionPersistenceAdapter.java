package dev.gad.helpdesk.ticket.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.application.dto.TicketStatusChangedEvent;
import dev.gad.helpdesk.ticket.application.dto.TicketTransitionReservation;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.port.out.TicketTransitionPort;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;
import dev.gad.helpdesk.ticket.domain.models.TicketLifecycle;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import tools.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class TicketTransitionPersistenceAdapter implements TicketTransitionPort {
    private static final String OPERATION = "TRANSITION_TICKET";

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public TicketTransitionPersistenceAdapter(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public TicketTransitionReservation reserve(UUID actorId, String key, String requestHash) {
        int inserted = jdbc.update(
                """
                INSERT INTO idempotency_request
                    (id, user_id, operation, request_key, request_hash, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (user_id, operation, request_key) DO NOTHING
                """,
                UUID.randomUUID(), actorId, OPERATION, key, requestHash,
                Timestamp.from(Instant.now()));
        return jdbc.queryForObject(
                """
                SELECT request_hash, response_body FROM idempotency_request
                WHERE user_id = ? AND operation = ? AND request_key = ? FOR UPDATE
                """,
                (rs, row) -> {
                    String body = rs.getString("response_body");
                    return new TicketTransitionReservation(
                            inserted == 1, rs.getString("request_hash"),
                            body == null ? null : json.readValue(body, TicketDetailView.class));
                }, actorId, OPERATION, key);
    }

    @Override
    public Optional<TicketLifecycle> findById(UUID ticketId) {
        return jdbc.query(
                "SELECT id, status, requester_id, assignee_id, resolved_at, version FROM ticket WHERE id = ?",
                (rs, row) -> {
                    Timestamp resolved = rs.getTimestamp("resolved_at");
                    return new TicketLifecycle(
                            rs.getObject("id", UUID.class),
                            TicketStatus.valueOf(rs.getString("status")),
                            rs.getObject("requester_id", UUID.class),
                            rs.getObject("assignee_id", UUID.class),
                            resolved == null ? null : resolved.toInstant(),
                            rs.getLong("version"));
                }, ticketId).stream().findFirst();
    }

    @Override
    public void save(
            TicketLifecycle before, TicketLifecycle after,
            TicketHistory history, TicketStatusChangedEvent event) {
        int updated = jdbc.update(
                """
                UPDATE ticket SET status = ?, resolved_at = ?, version = version + 1
                WHERE id = ? AND version = ?
                """,
                after.status().name(),
                after.resolvedAt() == null ? null : Timestamp.from(after.resolvedAt()),
                before.id(), before.version());
        if (updated != 1) {
            throw TicketFailure.transitionConflict();
        }
        jdbc.update(
                """
                INSERT INTO ticket_history
                    (id, ticket_id, actor_id, action, old_value, new_value, reason, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                history.id(), history.ticketId(), history.actorId(), history.action(),
                history.oldValue(), history.newValue(), history.reason(),
                Timestamp.from(history.createdAt()));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", event.eventId());
        payload.put("schemaVersion", 1);
        payload.put("eventType", "TicketStatusChanged");
        payload.put("occurredAt", event.occurredAt());
        payload.put("ticketId", event.ticketId());
        payload.put("actorUserId", event.actorUserId());
        payload.put("recipientUserIds", event.recipientUserIds());
        payload.put("data", Map.of("from", event.from(), "to", event.to()));
        jdbc.update(
                """
                INSERT INTO outbox_event (id, ticket_id, event_type, payload, created_at)
                VALUES (?, ?, 'TicketStatusChanged', ?::jsonb, ?)
                """,
                event.eventId(), event.ticketId(), json.writeValueAsString(payload),
                Timestamp.from(event.occurredAt()));
    }

    @Override
    public void complete(UUID actorId, String key, TicketDetailView result) {
        int updated = jdbc.update(
                """
                UPDATE idempotency_request SET response_body = ?::jsonb
                WHERE user_id = ? AND operation = ? AND request_key = ?
                """,
                json.writeValueAsString(result), actorId, OPERATION, key);
        if (updated != 1) {
            throw new IllegalStateException("No se pudo completar la reserva de transición");
        }
    }
}
