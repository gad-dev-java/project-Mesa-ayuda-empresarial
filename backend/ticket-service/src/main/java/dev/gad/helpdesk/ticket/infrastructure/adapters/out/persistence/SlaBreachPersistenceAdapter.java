package dev.gad.helpdesk.ticket.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.ticket.application.port.out.SlaBreachPort;
import dev.gad.helpdesk.ticket.domain.models.SlaBreachCandidate;
import dev.gad.helpdesk.ticket.domain.models.SlaBreachKind;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
public class SlaBreachPersistenceAdapter implements SlaBreachPort {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public SlaBreachPersistenceAdapter(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public List<SlaBreachCandidate> lockDue(Instant now, int limit) {
        return jdbc.query("""
                SELECT id, assignee_id, response_due_at, resolution_due_at,
                       first_responded_at, resolved_at, response_breached, resolution_breached
                FROM ticket
                WHERE (response_breached = FALSE AND response_due_at <= ?
                       AND (first_responded_at IS NULL OR first_responded_at > response_due_at))
                   OR (resolution_breached = FALSE AND resolution_due_at <= ?
                       AND (resolved_at IS NULL OR resolved_at > resolution_due_at))
                ORDER BY LEAST(response_due_at, resolution_due_at), id
                LIMIT ? FOR UPDATE SKIP LOCKED
                """, (rs, row) -> {
                    Timestamp responded = rs.getTimestamp("first_responded_at");
                    Timestamp resolved = rs.getTimestamp("resolved_at");
                    return new SlaBreachCandidate(
                            rs.getObject("id", UUID.class), rs.getObject("assignee_id", UUID.class),
                            rs.getTimestamp("response_due_at").toInstant(),
                            rs.getTimestamp("resolution_due_at").toInstant(),
                            responded == null ? null : responded.toInstant(),
                            resolved == null ? null : resolved.toInstant(),
                            rs.getBoolean("response_breached"), rs.getBoolean("resolution_breached"));
                }, Timestamp.from(now), Timestamp.from(now), limit);
    }

    @Override
    public void record(SlaBreachCandidate candidate, SlaBreachKind kind, Instant occurredAt) {
        String flag = kind == SlaBreachKind.FIRST_RESPONSE ? "response_breached" : "resolution_breached";
        String due = kind == SlaBreachKind.FIRST_RESPONSE ? "response_due_at" : "resolution_due_at";
        String completed = kind == SlaBreachKind.FIRST_RESPONSE ? "first_responded_at" : "resolved_at";
        int changed = jdbc.update("UPDATE ticket SET " + flag + " = TRUE, version = version + 1 "
                        + "WHERE id = ? AND " + flag + " = FALSE AND " + due + " <= ? "
                        + "AND (" + completed + " IS NULL OR " + completed + " > " + due + ")",
                candidate.ticketId(), Timestamp.from(occurredAt));
        if (changed != 1) {
            throw new IllegalStateException("El ticket cambió durante la detección SLA");
        }

        TicketHistory history = TicketHistory.slaBreached(candidate.ticketId(), kind, occurredAt);
        jdbc.update("""
                INSERT INTO ticket_history
                    (id, ticket_id, actor_id, action, old_value, new_value, reason, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, history.id(), history.ticketId(), history.actorId(), history.action(),
                history.oldValue(), history.newValue(), history.reason(), Timestamp.from(history.createdAt()));

        UUID eventId = UUID.randomUUID();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", eventId);
        payload.put("schemaVersion", 1);
        payload.put("eventType", "TicketSlaBreached");
        payload.put("occurredAt", occurredAt);
        payload.put("ticketId", candidate.ticketId());
        payload.put("actorUserId", null);
        payload.put("recipientUserIds", candidate.assigneeId() == null
                ? List.of() : List.of(candidate.assigneeId()));
        payload.put("data", Map.of("kind", kind.name(), "dueAt", candidate.dueAt(kind)));
        jdbc.update("""
                INSERT INTO outbox_event (id, ticket_id, event_type, payload, created_at)
                VALUES (?, ?, 'TicketSlaBreached', ?::jsonb, ?)
                """, eventId, candidate.ticketId(), json.writeValueAsString(payload), Timestamp.from(occurredAt));
    }
}
