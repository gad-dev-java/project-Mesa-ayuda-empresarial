package dev.gad.helpdesk.ticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.gad.helpdesk.ticket.application.dto.AddCommentCommand;
import dev.gad.helpdesk.ticket.application.service.TicketCommentService;
import dev.gad.helpdesk.ticket.domain.models.CommentVisibility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class TicketCommentIT {
    private static final UUID REQUESTER = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID TECHNICIAN = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID OTHER = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID ADMIN = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");

    @Container @ServiceConnection
    static PostgreSQLContainer database = new PostgreSQLContainer("postgres:18.7");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TicketCommentService service;

    @AfterEach
    void clean() {
        jdbc.update("DELETE FROM idempotency_request");
        jdbc.update("DELETE FROM outbox_event");
        jdbc.update("DELETE FROM ticket_comment");
        jdbc.update("DELETE FROM ticket_history");
        jdbc.update("DELETE FROM ticket");
        jdbc.update("DELETE FROM category");
    }

    @Test
    void publicConversationSetsFirstResponseOnceAndFiltersInternalNotes() throws Exception {
        UUID id = ticket("ASSIGNED");
        mvc.perform(comment(id, "PUBLIC", "Solicito ayuda", "requester-123").with(role(REQUESTER, "EMPLEADO")))
                .andExpect(status().isCreated());
        assertNull(jdbc.queryForObject("SELECT first_responded_at FROM ticket WHERE id = ?", Timestamp.class, id));
        mvc.perform(comment(id, "INTERNAL", "Nota reservada", "internal-123").with(role(TECHNICIAN, "TECNICO")))
                .andExpect(status().isCreated());
        assertNull(jdbc.queryForObject("SELECT first_responded_at FROM ticket WHERE id = ?", Timestamp.class, id));
        mvc.perform(comment(id, "PUBLIC", "Primera respuesta", "response-123").with(role(TECHNICIAN, "TECNICO")))
                .andExpect(status().isCreated());
        Timestamp first = jdbc.queryForObject("SELECT first_responded_at FROM ticket WHERE id = ?", Timestamp.class, id);
        mvc.perform(comment(id, "PUBLIC", "Segunda respuesta", "response-456").with(role(ADMIN, "ADMIN")))
                .andExpect(status().isCreated());
        assertEquals(first, jdbc.queryForObject("SELECT first_responded_at FROM ticket WHERE id = ?", Timestamp.class, id));
        mvc.perform(get("/api/v1/tickets/" + id).with(role(REQUESTER, "EMPLEADO")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.comments.length()").value(3))
                .andExpect(jsonPath("$.comments[1].body").value("Primera respuesta"))
                .andExpect(jsonPath("$.history.length()").value(3))
                .andExpect(jsonPath("$.history[?(@.action == 'INTERNAL_NOTE_ADDED')]").isEmpty());
        mvc.perform(get("/api/v1/tickets/" + id).with(role(TECHNICIAN, "TECNICO")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.comments.length()").value(4))
                .andExpect(jsonPath("$.history.length()").value(4));
        mvc.perform(get("/api/v1/tickets/" + id).with(jwt()
                        .jwt(token -> token.subject(REQUESTER.toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_EMPLEADO"),
                                new SimpleGrantedAuthority("ROLE_TECNICO"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.comments.length()").value(3));
        assertEquals(3L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
        assertEquals(4L, jdbc.queryForObject("SELECT count(*) FROM ticket_history", Long.class));
        assertEquals(1L, jdbc.queryForObject(
                "SELECT count(*) FROM ticket_history WHERE action = 'FIRST_RESPONSE'", Long.class));
        assertEquals(1L, jdbc.queryForObject(
                "SELECT count(*) FROM ticket_history WHERE action = 'INTERNAL_NOTE_ADDED'", Long.class));
        assertEquals(0L, jdbc.queryForObject(
                "SELECT count(*) FROM ticket_history WHERE new_value = 'Primera respuesta'", Long.class));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM outbox_event WHERE payload::text LIKE '%Primera respuesta%'", Long.class));
        assertEquals(REQUESTER.toString(), jdbc.queryForObject("""
                SELECT payload->'recipientUserIds'->>0 FROM outbox_event
                WHERE payload->'data'->>'commentId' =
                    (SELECT id::text FROM ticket_comment WHERE body = 'Primera respuesta')
                """, String.class));
    }

    @Test
    void rejectsInvalidPermissionsClosedAndBadBody() throws Exception {
        UUID id = ticket("ASSIGNED");
        mvc.perform(comment(id, "INTERNAL", "No", "requester-note-123").with(role(REQUESTER, "EMPLEADO")))
                .andExpect(status().isForbidden());
        mvc.perform(comment(id, "PUBLIC", "No", "other-tech-123").with(role(OTHER, "TECNICO")))
                .andExpect(status().isNotFound());
        mvc.perform(comment(id, "PUBLIC", "   ", "blank-body-123").with(role(REQUESTER, "EMPLEADO")))
                .andExpect(status().isBadRequest());
        mvc.perform(comment(id, "PUBLIC", "x".repeat(5001), "long-body-123").with(role(REQUESTER, "EMPLEADO")))
                .andExpect(status().isBadRequest());
        mvc.perform(comment(id, "PUBLIC", "No token", "no-token-123"))
                .andExpect(status().isUnauthorized());
        jdbc.update("UPDATE ticket SET status = 'CLOSED' WHERE id = ?", id);
        mvc.perform(comment(id, "PUBLIC", "Tardío", "closed-123").with(role(REQUESTER, "EMPLEADO")))
                .andExpect(status().isConflict());
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM ticket_comment", Long.class));
    }

    @Test
    void idempotentReplayReturnsSameCommentAndChangedBodyConflicts() throws Exception {
        UUID id = ticket("ASSIGNED");
        var request = comment(id, "PUBLIC", "Mensaje", "replay-123").with(role(REQUESTER, "EMPLEADO"));
        String first = mvc.perform(request).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String repeated = mvc.perform(comment(id, "PUBLIC", "Mensaje", "replay-123")
                .with(role(REQUESTER, "EMPLEADO"))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertEquals(first, repeated);
        mvc.perform(comment(id, "PUBLIC", "Distinto", "replay-123").with(role(REQUESTER, "EMPLEADO")))
                .andExpect(status().isConflict());
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM ticket_comment", Long.class));
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM ticket_history", Long.class));
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
    }

    @Test
    void outboxFailureRollsBackCommentResponseClockAndReservation() {
        UUID id = ticket("ASSIGNED");
        jdbc.execute("""
                CREATE FUNCTION hu07_block_outbox() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN IF NEW.event_type = 'PublicCommentAdded' THEN RAISE EXCEPTION 'blocked'; END IF;
                RETURN NEW; END $$
                """);
        jdbc.execute("""
                CREATE TRIGGER hu07_block_outbox_trigger BEFORE INSERT ON outbox_event
                FOR EACH ROW EXECUTE FUNCTION hu07_block_outbox()
                """);
        try {
            assertThrows(RuntimeException.class, () -> service.add(
                    new AddCommentCommand(id, "Respuesta", CommentVisibility.PUBLIC),
                    "failed-outbox-123", TECHNICIAN, Set.of("TECNICO")));
        } finally {
            jdbc.execute("DROP TRIGGER hu07_block_outbox_trigger ON outbox_event");
            jdbc.execute("DROP FUNCTION hu07_block_outbox()");
        }
        assertNull(jdbc.queryForObject("SELECT first_responded_at FROM ticket WHERE id = ?", Timestamp.class, id));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM ticket_comment", Long.class));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM ticket_history", Long.class));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM idempotency_request", Long.class));
    }

    private UUID ticket(String status) {
        UUID category = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("INSERT INTO category (id, name, active) VALUES (?, ?, true)", category, "Category-" + category);
        jdbc.update("""
                INSERT INTO ticket (id, title, description, status, priority, category_id,
                    requester_id, assignee_id, created_at, response_sla_minutes,
                    resolution_sla_minutes, response_due_at, resolution_due_at)
                VALUES (?, 'Ticket de prueba', 'Descripción suficiente de prueba', ?, 'MEDIUM',
                    ?, ?, ?, ?, 120, 1440, ?, ?)
                """, id, status, category, REQUESTER, TECHNICIAN, Timestamp.from(now),
                Timestamp.from(now.plusSeconds(7200)), Timestamp.from(now.plusSeconds(86400)));
        return id;
    }

    private static MockHttpServletRequestBuilder comment(UUID ticket, String visibility, String body, String key) {
        return post("/api/v1/tickets/" + ticket + "/comments")
                .header("Idempotency-Key", key).contentType("application/json")
                .content("{\"visibility\":\"" + visibility + "\",\"body\":\"" + body + "\"}");
    }

    private static RequestPostProcessor role(UUID actor, String role) {
        return jwt().jwt(token -> token.subject(actor.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
