package dev.gad.helpdesk.ticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import dev.gad.helpdesk.ticket.application.port.out.TicketEventPublisherPort;
import dev.gad.helpdesk.ticket.application.service.OutboxPublisherService;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class OutboxPublisherIT {
    @Container @ServiceConnection
    static PostgreSQLContainer database = new PostgreSQLContainer("postgres:18.7");

    @Autowired JdbcTemplate jdbc;
    @Autowired OutboxPublisherService publisher;
    @MockitoBean TicketEventPublisherPort kafka;

    @AfterEach
    void clean() {
        jdbc.update("DELETE FROM outbox_event");
        jdbc.update("DELETE FROM ticket_history");
        jdbc.update("DELETE FROM ticket_comment");
        jdbc.update("DELETE FROM ticket");
        jdbc.update("DELETE FROM category");
    }

    @Test
    void failedKafkaSendKeepsEventPendingThenRecoveryMarksItPublished() {
        UUID ticketId = ticket();
        UUID eventId = UUID.randomUUID();
        String payload = "{\"eventId\":\"" + eventId + "\"}";
        jdbc.update("""
                INSERT INTO outbox_event (id, ticket_id, event_type, payload, created_at)
                VALUES (?, ?, 'TicketCreated', ?::jsonb, ?)
                """, eventId, ticketId, payload, Timestamp.from(Instant.now()));
        String storedPayload = jdbc.queryForObject(
                "SELECT payload::text FROM outbox_event WHERE id = ?", String.class, eventId);
        doThrow(new IllegalStateException("broker unavailable"))
                .doNothing().when(kafka).publish(eq(ticketId), anyString());
        publisher.publishPending();
        assertNull(jdbc.queryForObject("SELECT published_at FROM outbox_event WHERE id = ?",
                Timestamp.class, eventId));
        publisher.publishPending();
        assertNotNull(jdbc.queryForObject("SELECT published_at FROM outbox_event WHERE id = ?",
                Timestamp.class, eventId));
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
        verify(kafka, org.mockito.Mockito.times(2)).publish(ticketId, storedPayload);
    }

    private UUID ticket() {
        UUID categoryId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("INSERT INTO category (id, name, active) VALUES (?, ?, true)",
                categoryId, "Category-" + categoryId);
        jdbc.update("""
                INSERT INTO ticket (id, title, description, status, priority, category_id,
                    requester_id, created_at, response_sla_minutes, resolution_sla_minutes,
                    response_due_at, resolution_due_at)
                VALUES (?, 'Ticket de prueba', 'Descripción suficiente de prueba', 'NEW', 'MEDIUM',
                    ?, ?, ?, 120, 1440, ?, ?)
                """, ticketId, categoryId, UUID.randomUUID(), Timestamp.from(now),
                Timestamp.from(now.plusSeconds(7200)), Timestamp.from(now.plusSeconds(86400)));
        return ticketId;
    }
}
