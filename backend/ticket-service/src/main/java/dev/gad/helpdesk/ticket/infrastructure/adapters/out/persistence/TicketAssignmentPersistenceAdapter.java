package dev.gad.helpdesk.ticket.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.ticket.application.dto.AssignmentReservation;
import dev.gad.helpdesk.ticket.application.dto.TicketAssignedEvent;
import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.port.out.TicketAssignmentPort;
import dev.gad.helpdesk.ticket.domain.models.TicketAssignment;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;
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
public class TicketAssignmentPersistenceAdapter implements TicketAssignmentPort {
    private static final String OPERATION = "ASSIGN_TICKET";

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public TicketAssignmentPersistenceAdapter(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public AssignmentReservation reserve(UUID actorId, String key, String requestHash) {
        int inserted =
                jdbc.update(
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
                    return new AssignmentReservation(
                            inserted == 1, rs.getString("request_hash"),
                            body == null ? null : json.readValue(body, TicketDetailView.class));
                },
                actorId, OPERATION, key);
    }

    @Override
    public Optional<TicketAssignment> findById(UUID ticketId) {
        return jdbc.query(
                        "SELECT id, status, assignee_id, version FROM ticket WHERE id = ?",
                        (rs, row) ->
                                new TicketAssignment(
                                        rs.getObject("id", UUID.class),
                                        TicketStatus.valueOf(rs.getString("status")),
                                        rs.getObject("assignee_id", UUID.class),
                                        rs.getLong("version")),
                        ticketId)
                .stream()
                .findFirst();
    }

    @Override
    public void save(
            TicketAssignment before, TicketAssignment after, TicketHistory history,
            TicketAssignedEvent event) {
        int updated =
                jdbc.update(
                        """
                        UPDATE ticket SET assignee_id = ?, status = ?, version = version + 1
                        WHERE id = ? AND version = ?
                        """,
                        after.assigneeId(), after.status().name(),
                        before.ticketId(), before.version());
        if (updated != 1) {
            throw TicketFailure.assignmentConflict();
        }
        jdbc.update(
                """
                INSERT INTO ticket_history
                    (id, ticket_id, actor_id, action, old_value, new_value, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                history.id(), history.ticketId(), history.actorId(), history.action(),
                history.oldValue(), history.newValue(), Timestamp.from(history.createdAt()));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("assigneeId", event.assigneeId());
        data.put("previousAssigneeId", event.previousAssigneeId());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", event.eventId());
        payload.put("schemaVersion", 1);
        payload.put("eventType", "TicketAssigned");
        payload.put("occurredAt", event.occurredAt());
        payload.put("ticketId", event.ticketId());
        payload.put("actorUserId", event.actorUserId());
        payload.put("recipientUserIds", List.of(event.assigneeId()));
        payload.put("data", data);
        jdbc.update(
                """
                INSERT INTO outbox_event (id, ticket_id, event_type, payload, created_at)
                VALUES (?, ?, 'TicketAssigned', ?::jsonb, ?)
                """,
                event.eventId(), event.ticketId(), json.writeValueAsString(payload),
                Timestamp.from(event.occurredAt()));
    }

    @Override
    public void complete(UUID actorId, String key, TicketDetailView result) {
        int updated =
                jdbc.update(
                        """
                        UPDATE idempotency_request SET response_body = ?::jsonb
                        WHERE user_id = ? AND operation = ? AND request_key = ?
                        """,
                        json.writeValueAsString(result), actorId, OPERATION, key);
        if (updated != 1) {
            throw new IllegalStateException("No se pudo completar la reserva de asignación");
        }
    }
}
