package dev.gad.helpdesk.ticket.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.ticket.application.dto.IdempotencyReservation;
import dev.gad.helpdesk.ticket.application.dto.TicketCreatedEvent;
import dev.gad.helpdesk.ticket.application.dto.TicketCreationResult;
import dev.gad.helpdesk.ticket.application.port.out.TicketCreationPort;
import dev.gad.helpdesk.ticket.domain.models.Ticket;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import tools.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Repository
public class TicketPersistenceAdapter implements TicketCreationPort {
    private static final String CREATE_TICKET = "CREATE_TICKET";

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public TicketPersistenceAdapter(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public IdempotencyReservation reserve(UUID requesterId, String key, String requestHash) {
        int inserted =
                jdbc.update(
                        """
                        INSERT INTO idempotency_request
                            (id, user_id, operation, request_key, request_hash, created_at)
                        VALUES (?, ?, ?, ?, ?, ?)
                        ON CONFLICT (user_id, operation, request_key) DO NOTHING
                        """,
                        UUID.randomUUID(),
                        requesterId,
                        CREATE_TICKET,
                        key,
                        requestHash,
                        Timestamp.from(Instant.now()));
        return jdbc.queryForObject(
                """
                SELECT request_hash, response_body
                FROM idempotency_request
                WHERE user_id = ? AND operation = ? AND request_key = ?
                FOR UPDATE
                """,
                (rs, row) -> {
                    String body = rs.getString("response_body");
                    return new IdempotencyReservation(
                            inserted == 1,
                            rs.getString("request_hash"),
                            body == null ? null : json.readValue(body, TicketCreationResult.class));
                },
                requesterId,
                CREATE_TICKET,
                key);
    }

    @Override
    public void save(TicketCreationResult result, TicketCreatedEvent event) {
        Ticket ticket = result.ticket();
        TicketHistory history = result.history();
        jdbc.update(
                """
                INSERT INTO ticket
                    (id, title, description, status, priority, category_id, requester_id,
                     created_at, response_sla_minutes, resolution_sla_minutes,
                     response_due_at, resolution_due_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                ticket.id(),
                ticket.title(),
                ticket.description(),
                ticket.status().name(),
                ticket.priority().name(),
                ticket.categoryId(),
                ticket.requesterId(),
                Timestamp.from(ticket.createdAt()),
                ticket.responseSlaMinutes(),
                ticket.resolutionSlaMinutes(),
                Timestamp.from(ticket.responseDueAt()),
                Timestamp.from(ticket.resolutionDueAt()));
        jdbc.update(
                """
                INSERT INTO ticket_history
                    (id, ticket_id, actor_id, action, old_value, new_value, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                history.id(),
                history.ticketId(),
                history.actorId(),
                history.action(),
                history.oldValue(),
                history.newValue(),
                Timestamp.from(history.createdAt()));

        Map<String, Object> payload =
                Map.of(
                        "eventId", event.eventId(),
                        "schemaVersion", 1,
                        "eventType", "TicketCreated",
                        "occurredAt", event.occurredAt(),
                        "ticketId", event.ticketId(),
                        "actorUserId", event.actorUserId(),
                        "recipientUserIds", event.recipientUserIds(),
                        "data",
                                Map.of(
                                        "title", event.title(),
                                        "priority", event.priority(),
                                        "requesterId", event.actorUserId()));
        jdbc.update(
                """
                INSERT INTO outbox_event
                    (id, ticket_id, event_type, payload, created_at)
                VALUES (?, ?, ?, ?::jsonb, ?)
                """,
                event.eventId(),
                event.ticketId(),
                "TicketCreated",
                json.writeValueAsString(payload),
                Timestamp.from(event.occurredAt()));
    }

    @Override
    public void complete(UUID requesterId, String key, TicketCreationResult result) {
        int updated =
                jdbc.update(
                        """
                        UPDATE idempotency_request
                        SET response_body = ?::jsonb
                        WHERE user_id = ? AND operation = ? AND request_key = ?
                        """,
                        json.writeValueAsString(result),
                        requesterId,
                        CREATE_TICKET,
                        key);
        if (updated != 1) {
            throw new IllegalStateException("No se pudo completar la reserva de idempotencia");
        }
    }
}
