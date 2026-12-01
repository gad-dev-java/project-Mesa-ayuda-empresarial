package dev.gad.helpdesk.ticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.gad.helpdesk.ticket.application.dto.Technician;
import dev.gad.helpdesk.ticket.application.dto.AssignTicketCommand;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.port.out.TechnicianDirectoryPort;
import dev.gad.helpdesk.ticket.application.service.TicketAssignmentService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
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
class TicketAssignmentIT {
    private static final UUID ADMIN = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
    private static final UUID EMPLOYEE = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID FIRST = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID SECOND = UUID.fromString("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee");

    @Container @ServiceConnection
    static PostgreSQLContainer database = new PostgreSQLContainer("postgres:18.7");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TicketAssignmentService assignments;
    @MockitoBean TechnicianDirectoryPort directory;

    @BeforeEach
    void directoryUsers() {
        when(directory.activeTechnicians()).thenReturn(List.of(new Technician(FIRST, "Técnico Uno")));
        when(directory.isActiveTechnician(FIRST)).thenReturn(true);
        when(directory.isActiveTechnician(SECOND)).thenReturn(true);
    }

    @AfterEach
    void cleanDatabase() {
        jdbc.update("DELETE FROM idempotency_request");
        jdbc.update("DELETE FROM outbox_event");
        jdbc.update("DELETE FROM ticket_history");
        jdbc.update("DELETE FROM ticket");
        jdbc.update("DELETE FROM category");
    }

    @Test
    void listsOnlyActiveTechniciansAndRestrictsAdministratorOperations() throws Exception {
        mvc.perform(get("/api/v1/technicians").with(role(ADMIN, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(FIRST.toString()));
        mvc.perform(get("/api/v1/technicians").with(role(EMPLOYEE, "EMPLEADO")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/technicians")).andExpect(status().isUnauthorized());
        UUID ticket = ticket("NEW", null);
        mvc.perform(assign(ticket, FIRST, 0, "una-clave-123", EMPLOYEE, "EMPLEADO"))
                .andExpect(status().isForbidden());
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
    }

    @Test
    void assignmentReassignmentAuditEventAndReplayAreAtomic() throws Exception {
        UUID ticket = ticket("NEW", null);
        mvc.perform(assign(ticket, FIRST, 0, "primera-clave-123", ADMIN, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.history[0].actorId").value(ADMIN.toString()));
        mvc.perform(assign(ticket, FIRST, 0, "primera-clave-123", ADMIN, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
        assertEquals(FIRST.toString(), jdbc.queryForObject(
                "SELECT payload->'data'->>'assigneeId' FROM outbox_event WHERE ticket_id = ?",
                String.class, ticket));
        mvc.perform(assign(ticket, SECOND, 1, "segunda-clave-123", ADMIN, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.version").value(2));
        assertEquals(FIRST.toString(), jdbc.queryForObject(
                "SELECT old_value FROM ticket_history WHERE ticket_id = ? AND action = 'REASSIGNED'",
                String.class, ticket));
        assertEquals(SECOND.toString(), jdbc.queryForObject(
                "SELECT new_value FROM ticket_history WHERE ticket_id = ? AND action = 'REASSIGNED'",
                String.class, ticket));
        mvc.perform(assign(ticket, SECOND, 1, "segunda-clave-123", ADMIN, "ADMIN"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        assertEquals(2L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
        mvc.perform(get("/api/v1/tickets/" + ticket).with(role(SECOND, "TECNICO")))
                .andExpect(status().isOk());
    }

    @Test
    void invalidTechnicianClosedAndStaleVersionDoNotWriteEffects() throws Exception {
        UUID ticket = ticket("NEW", null);
        mvc.perform(assign(ticket, UUID.randomUUID(), 0, "invalid-tech-123", ADMIN, "ADMIN"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(assign(ticket, FIRST, 1, "stale-version-123", ADMIN, "ADMIN"))
                .andExpect(status().isConflict());
        jdbc.update("UPDATE ticket SET status = 'CLOSED' WHERE id = ?", ticket);
        mvc.perform(assign(ticket, FIRST, 0, "closed-ticket-123", ADMIN, "ADMIN"))
                .andExpect(status().isConflict());
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM ticket_history", Long.class));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM idempotency_request", Long.class));
    }

    @Test
    void concurrentAssignmentsAllowOnlyOneVersionWinner() throws Exception {
        UUID ticket = ticket("NEW", null);
        CountDownLatch bothValidated = new CountDownLatch(2);
        when(directory.isActiveTechnician(any())).thenAnswer(invocation -> {
            bothValidated.countDown();
            if (!bothValidated.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Las dos asignaciones no llegaron al control optimista");
            }
            return true;
        });
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> attempt(ticket, FIRST, "concurrent-one-123"));
            var second = pool.submit(() -> attempt(ticket, SECOND, "concurrent-two-123"));
            var results = List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertEquals(1, results.stream().filter("SUCCESS"::equals).count());
            assertEquals(1, results.stream().filter("ASSIGNMENT_CONFLICT"::equals).count());
        }
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM ticket_history", Long.class));
        assertEquals(1L, jdbc.queryForObject("SELECT version FROM ticket WHERE id = ?", Long.class, ticket));
    }

    private String attempt(UUID ticket, UUID assignee, String key) {
        try {
            assignments.assign(new AssignTicketCommand(ticket, assignee, 0), key, ADMIN, Set.of("ADMIN"));
            return "SUCCESS";
        } catch (TicketFailure failure) {
            return failure.reason().name();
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
                    resolution_sla_minutes, response_due_at, resolution_due_at)
                VALUES (?, 'Ticket de prueba', 'Descripción suficiente de prueba', ?, 'MEDIUM',
                    ?, ?, ?, ?, 120, 1440, ?, ?)
                """, id, status, category, EMPLOYEE, assignee, Timestamp.from(now),
                Timestamp.from(now.plusSeconds(7200)), Timestamp.from(now.plusSeconds(86400)));
        return id;
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder assign(
            UUID ticket, UUID technician, long version, String key, UUID actor, String role) {
        return post("/api/v1/tickets/" + ticket + "/assign")
                .with(role(actor, role)).header("Idempotency-Key", key)
                .contentType("application/json")
                .content("{\"assigneeId\":\"" + technician + "\",\"expectedVersion\":" + version + "}");
    }

    private static RequestPostProcessor role(UUID actorId, String role) {
        return jwt().jwt(token -> token.subject(actorId.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
