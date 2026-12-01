package dev.gad.helpdesk.ticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.gad.helpdesk.ticket.application.dto.TransitionTicketCommand;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.service.TicketTransitionService;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;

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
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class TicketTransitionIT {
    private static final UUID REQUESTER = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID TECHNICIAN = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID OTHER = UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");
    private static final UUID ADMIN = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");

    @Container @ServiceConnection
    static PostgreSQLContainer database = new PostgreSQLContainer("postgres:18.7");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TicketTransitionService transitions;

    @AfterEach
    void cleanDatabase() {
        jdbc.update("DELETE FROM idempotency_request");
        jdbc.update("DELETE FROM outbox_event");
        jdbc.update("DELETE FROM ticket_history");
        jdbc.update("DELETE FROM ticket");
        jdbc.update("DELETE FROM category");
    }

    @Test
    void technicianWorkflowSavesReasonAndNotifiesRequester() throws Exception {
        UUID ticket = ticket("ASSIGNED", TECHNICIAN);
        var first = request(ticket, "IN_PROGRESS", 0, "Investigando incidente", "key-start-123")
                .with(role(TECHNICIAN, "TECNICO"));
        mvc.perform(first).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.history[0].reason").value("Investigando incidente"))
                .andExpect(jsonPath("$.history[0].actorId").value(TECHNICIAN.toString()));
        assertEquals(REQUESTER.toString(), jdbc.queryForObject(
                "SELECT payload->'recipientUserIds'->>0 FROM outbox_event WHERE ticket_id = ?",
                String.class, ticket));
        assertEquals("IN_PROGRESS", jdbc.queryForObject(
                "SELECT payload->'data'->>'to' FROM outbox_event WHERE ticket_id = ?",
                String.class, ticket));
        mvc.perform(request(ticket, "WAITING_FOR_USER", 1, null, "key-wait-123")
                .with(role(TECHNICIAN, "TECNICO"))).andExpect(status().isOk());
        mvc.perform(request(ticket, "IN_PROGRESS", 2, null, "key-resume-123")
                .with(role(ADMIN, "ADMIN"))).andExpect(status().isOk());
        mvc.perform(request(ticket, "RESOLVED", 3, "Solución aplicada", "key-resolve-123")
                .with(role(TECHNICIAN, "TECNICO"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty());
        Instant resolvedAt = jdbc.queryForObject(
                "SELECT resolved_at FROM ticket WHERE id = ?", Timestamp.class, ticket).toInstant();
        mvc.perform(request(ticket, "CLOSED", 4, null, "key-close-123")
                .with(role(REQUESTER, "EMPLEADO"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.version").value(5));
        assertEquals(resolvedAt, jdbc.queryForObject(
                "SELECT resolved_at FROM ticket WHERE id = ?", Timestamp.class, ticket).toInstant());
        assertEquals(5L, jdbc.queryForObject("SELECT count(*) FROM ticket_history", Long.class));
        assertEquals(5L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
    }

    @Test
    void requesterReopensResolvedTicketButAdministratorCannot() throws Exception {
        UUID ticket = ticket("RESOLVED", TECHNICIAN);
        mvc.perform(request(ticket, "IN_PROGRESS", 0, null, "admin-reopen-123")
                .with(role(ADMIN, "ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(request(ticket, "IN_PROGRESS", 0, "Persiste el problema", "user-reopen-123")
                .with(role(REQUESTER, "EMPLEADO"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.resolvedAt").isEmpty());
        assertNull(jdbc.queryForObject(
                "SELECT resolved_at FROM ticket WHERE id = ?", Timestamp.class, ticket));
        assertEquals(TECHNICIAN.toString(), jdbc.queryForObject(
                "SELECT payload->'recipientUserIds'->>0 FROM outbox_event WHERE ticket_id = ?",
                String.class, ticket));
    }

    @Test
    void rejectsInvalidStateUnauthorizedActorAndStaleVersion() throws Exception {
        UUID ticket = ticket("ASSIGNED", TECHNICIAN);
        mvc.perform(request(ticket, "RESOLVED", 0, null, "invalid-state-123")
                .with(role(TECHNICIAN, "TECNICO"))).andExpect(status().isConflict());
        mvc.perform(request(ticket, "IN_PROGRESS", 0, null, "wrong-tech-123")
                .with(role(OTHER, "TECNICO"))).andExpect(status().isForbidden());
        mvc.perform(request(ticket, "IN_PROGRESS", 0, null, "wrong-user-123")
                .with(role(OTHER, "EMPLEADO"))).andExpect(status().isForbidden());
        mvc.perform(request(ticket, "IN_PROGRESS", 0, null, "missing-token-123"))
                .andExpect(status().isUnauthorized());
        mvc.perform(request(ticket, "IN_PROGRESS", 1, null, "stale-version-123")
                .with(role(TECHNICIAN, "TECNICO"))).andExpect(status().isConflict());
        mvc.perform(request(ticket, "IN_PROGRESS", 0, "x".repeat(501), "long-reason-123")
                .with(role(TECHNICIAN, "TECNICO"))).andExpect(status().isBadRequest());
        jdbc.update("UPDATE ticket SET status = 'CLOSED' WHERE id = ?", ticket);
        mvc.perform(request(ticket, "IN_PROGRESS", 0, null, "closed-ticket-123")
                .with(role(ADMIN, "ADMIN"))).andExpect(status().isConflict());
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM ticket_history", Long.class));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM idempotency_request", Long.class));
    }

    @Test
    void replayReturnsSameResponseWithoutDuplicatingAndDifferentBodyConflicts() throws Exception {
        UUID ticket = ticket("ASSIGNED", TECHNICIAN);
        var first = request(ticket, "IN_PROGRESS", 0, "Analizando", "repeat-key-123")
                .with(role(TECHNICIAN, "TECNICO"));
        mvc.perform(first).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(request(ticket, "IN_PROGRESS", 0, "Analizando", "repeat-key-123")
                .with(role(TECHNICIAN, "TECNICO")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(request(ticket, "WAITING_FOR_USER", 0, "Analizando", "repeat-key-123")
                .with(role(TECHNICIAN, "TECNICO"))).andExpect(status().isConflict());
        mvc.perform(request(ticket, "IN_PROGRESS", 1, null, "new-key-same-state-123")
                .with(role(TECHNICIAN, "TECNICO"))).andExpect(status().isConflict());
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM ticket_history", Long.class));
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM idempotency_request", Long.class));
    }

    @Test
    void concurrentTransitionsHaveOneWinnerAndOneConflict() throws Exception {
        UUID ticket = ticket("ASSIGNED", TECHNICIAN);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var one = pool.submit(() -> attempt(start, ticket, "concurrent-one-123"));
            var two = pool.submit(() -> attempt(start, ticket, "concurrent-two-123"));
            start.countDown();
            List<String> outcomes = List.of(
                    one.get(10, TimeUnit.SECONDS), two.get(10, TimeUnit.SECONDS));
            assertEquals(1, outcomes.stream().filter("SUCCESS"::equals).count());
            assertEquals(1, outcomes.stream().filter("TRANSITION_CONFLICT"::equals).count());
        }
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM ticket_history", Long.class));
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
    }

    @Test
    void outboxFailureRollsBackStatusHistoryAndIdempotency() {
        UUID ticket = ticket("ASSIGNED", TECHNICIAN);
        jdbc.execute("""
                CREATE FUNCTION hu06_block_outbox() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                  IF NEW.event_type = 'TicketStatusChanged' THEN
                    RAISE EXCEPTION 'outbox bloqueado para prueba';
                  END IF;
                  RETURN NEW;
                END $$
                """);
        jdbc.execute("""
                CREATE TRIGGER hu06_block_outbox_trigger BEFORE INSERT ON outbox_event
                FOR EACH ROW EXECUTE FUNCTION hu06_block_outbox()
                """);
        try {
            assertThrows(RuntimeException.class, () -> transitions.transition(
                    new TransitionTicketCommand(ticket, TicketStatus.IN_PROGRESS, "Prueba", 0),
                    "outbox-failure-123", TECHNICIAN, Set.of("TECNICO")));
        } finally {
            jdbc.execute("DROP TRIGGER hu06_block_outbox_trigger ON outbox_event");
            jdbc.execute("DROP FUNCTION hu06_block_outbox()");
        }
        assertEquals("ASSIGNED", jdbc.queryForObject(
                "SELECT status FROM ticket WHERE id = ?", String.class, ticket));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM ticket_history", Long.class));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM idempotency_request", Long.class));
    }

    private String attempt(CountDownLatch start, UUID ticket, String key) {
        try {
            start.await(5, TimeUnit.SECONDS);
            transitions.transition(
                    new TransitionTicketCommand(ticket, TicketStatus.IN_PROGRESS, null, 0),
                    key, TECHNICIAN, Set.of("TECNICO"));
            return "SUCCESS";
        } catch (TicketFailure failure) {
            return failure.reason().name();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(error);
        }
    }

    private UUID ticket(String status, UUID assignee) {
        UUID category = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("INSERT INTO category (id, name, active) VALUES (?, ?, true)",
                category, "Category-" + category);
        jdbc.update("""
                INSERT INTO ticket (id, title, description, status, priority, category_id,
                    requester_id, assignee_id, created_at, response_sla_minutes,
                    resolution_sla_minutes, response_due_at, resolution_due_at, resolved_at)
                VALUES (?, 'Ticket de prueba', 'Descripción suficiente de prueba', ?, 'MEDIUM',
                    ?, ?, ?, ?, 120, 1440, ?, ?, ?)
                """, id, status, category, REQUESTER, assignee, Timestamp.from(now),
                Timestamp.from(now.plusSeconds(7200)), Timestamp.from(now.plusSeconds(86400)),
                status.equals("RESOLVED") ? Timestamp.from(now) : null);
        return id;
    }

    private static MockHttpServletRequestBuilder request(
            UUID ticket, String next, long version, String reason, String key) {
        String body = "{\"newStatus\":\"" + next + "\",\"expectedVersion\":" + version
                + (reason == null ? "" : ",\"reason\":\"" + reason + "\"") + "}";
        return post("/api/v1/tickets/" + ticket + "/transition")
                .header("Idempotency-Key", key)
                .contentType("application/json")
                .content(body);
    }

    private static RequestPostProcessor role(UUID actor, String role) {
        return jwt().jwt(token -> token.subject(actor.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
