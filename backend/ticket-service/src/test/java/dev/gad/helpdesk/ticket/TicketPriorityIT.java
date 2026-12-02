package dev.gad.helpdesk.ticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.gad.helpdesk.ticket.application.dto.ChangeTicketPriorityCommand;
import dev.gad.helpdesk.ticket.application.service.TicketPriorityService;
import dev.gad.helpdesk.ticket.domain.models.Priority;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.GenericContainer;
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
class TicketPriorityIT {
    private static final UUID ADMIN = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");
    private static final UUID EMPLOYEE = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final String METRICS = "/api/v1/metrics/overview?from=2026-01-01&to=2026-01-31";
    private static final Instant CREATED = Instant.parse("2026-01-03T10:00:00Z");

    @Container @ServiceConnection
    static PostgreSQLContainer database = new PostgreSQLContainer("postgres:18.7");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:8.2.11").withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TicketPriorityService service;

    @AfterEach
    void clean() {
        jdbc.update("DELETE FROM idempotency_request");
        jdbc.update("DELETE FROM outbox_event");
        jdbc.update("DELETE FROM ticket_history");
        jdbc.update("DELETE FROM ticket");
        jdbc.update("DELETE FROM category");
    }

    @Test
    void changeAuditsAndRefreshesCachedMetricsWithoutRecalculatingSla() throws Exception {
        UUID id = ticket("NEW");
        Timestamp responseDue = jdbc.queryForObject(
                "SELECT response_due_at FROM ticket WHERE id = ?", Timestamp.class, id);
        Timestamp resolutionDue = jdbc.queryForObject(
                "SELECT resolution_due_at FROM ticket WHERE id = ?", Timestamp.class, id);
        long revision = revision();
        mvc.perform(get(METRICS).with(role(ADMIN, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.byPriority.MEDIUM").value(1))
                .andExpect(jsonPath("$.byPriority.HIGH").value(0));

        mvc.perform(change(id, "HIGH", "  Impacto elevado  ", 0, "priority-change-123")
                        .with(role(ADMIN, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.history[0].action").value("PRIORITY_CHANGED"))
                .andExpect(jsonPath("$.history[0].oldValue").value("MEDIUM"))
                .andExpect(jsonPath("$.history[0].newValue").value("HIGH"))
                .andExpect(jsonPath("$.history[0].reason").value("Impacto elevado"));
        assertEquals(responseDue, jdbc.queryForObject(
                "SELECT response_due_at FROM ticket WHERE id = ?", Timestamp.class, id));
        assertEquals(resolutionDue, jdbc.queryForObject(
                "SELECT resolution_due_at FROM ticket WHERE id = ?", Timestamp.class, id));
        assertEquals(revision + 1, revision());
        mvc.perform(get(METRICS).with(role(ADMIN, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.byPriority.MEDIUM").value(0))
                .andExpect(jsonPath("$.byPriority.HIGH").value(1));
        mvc.perform(get("/api/v1/tickets/" + id).with(role(EMPLOYEE, "EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value("HIGH"))
                .andExpect(jsonPath("$.history[0].reason").value("Impacto elevado"));

        mvc.perform(change(id, "HIGH", "  Impacto elevado  ", 0, "priority-change-123")
                        .with(role(ADMIN, "ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(change(id, "HIGH", "otro motivo", 0, "priority-change-123")
                        .with(role(ADMIN, "ADMIN")))
                .andExpect(status().isConflict());
        mvc.perform(change(id, "HIGH", "Sin cambio", 1, "priority-same-123")
                        .with(role(ADMIN, "ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        assertEquals(1L, jdbc.queryForObject(
                "SELECT count(*) FROM ticket_history WHERE ticket_id = ?", Long.class, id));
        assertEquals(revision + 1, revision());
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM outbox_event", Long.class));
    }

    @Test
    void rejectsInvalidReasonClosedTicketStaleVersionAndNonAdminWithoutEffects() throws Exception {
        UUID id = ticket("NEW");
        long revision = revision();
        mvc.perform(change(id, "HIGH", "Motivo", 0, "employee-change-123")
                        .with(role(EMPLOYEE, "EMPLEADO")))
                .andExpect(status().isForbidden());
        mvc.perform(change(id, "HIGH", "  ", 0, "blank-reason-123")
                        .with(role(ADMIN, "ADMIN")))
                .andExpect(status().isBadRequest());
        mvc.perform(change(id, "HIGH", "Motivo", 1, "stale-version-123")
                        .with(role(ADMIN, "ADMIN")))
                .andExpect(status().isConflict());
        mvc.perform(change(UUID.randomUUID(), "HIGH", "Motivo", 0, "missing-ticket-123")
                        .with(role(ADMIN, "ADMIN")))
                .andExpect(status().isNotFound());
        mvc.perform(change(id, "HIGH", "Motivo", 0, "no-token-123"))
                .andExpect(status().isUnauthorized());
        jdbc.update("UPDATE ticket SET status = 'CLOSED' WHERE id = ?", id);
        long afterClose = revision();
        mvc.perform(change(id, "HIGH", "Motivo", 0, "closed-ticket-123")
                        .with(role(ADMIN, "ADMIN")))
                .andExpect(status().isConflict());
        assertEquals(afterClose, revision());
        assertEquals("MEDIUM", jdbc.queryForObject(
                "SELECT priority FROM ticket WHERE id = ?", String.class, id));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM ticket_history", Long.class));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM idempotency_request", Long.class));
        assertEquals(revision + 1, afterClose);
    }

    @Test
    void failedHistoryInsertRollsBackPriorityMetricsRevisionAndReservation() {
        UUID id = ticket("NEW");
        long revision = revision();
        jdbc.execute("""
                CREATE FUNCTION hu14_block_history() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN IF NEW.action = 'PRIORITY_CHANGED' THEN RAISE EXCEPTION 'blocked'; END IF;
                RETURN NEW; END $$
                """);
        jdbc.execute("""
                CREATE TRIGGER hu14_block_history_trigger BEFORE INSERT ON ticket_history
                FOR EACH ROW EXECUTE FUNCTION hu14_block_history()
                """);
        try {
            assertThrows(RuntimeException.class, () -> service.changePriority(
                    new ChangeTicketPriorityCommand(id, Priority.HIGH, "Impacto elevado", 0),
                    "failed-history-123", ADMIN, Set.of("ADMIN")));
        } finally {
            jdbc.execute("DROP TRIGGER hu14_block_history_trigger ON ticket_history");
            jdbc.execute("DROP FUNCTION hu14_block_history()");
        }
        assertEquals("MEDIUM", jdbc.queryForObject(
                "SELECT priority FROM ticket WHERE id = ?", String.class, id));
        assertEquals(revision, revision());
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM ticket_history", Long.class));
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM idempotency_request", Long.class));
    }

    private long revision() {
        return jdbc.queryForObject("SELECT revision FROM ticket_metrics_revision WHERE id = 1", Long.class);
    }

    private UUID ticket(String state) {
        UUID category = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO category (id, name, active) VALUES (?, ?, true)",
                category, "Priority-" + category);
        jdbc.update("""
                INSERT INTO ticket (id, title, description, status, priority, category_id,
                    requester_id, created_at, response_sla_minutes, resolution_sla_minutes,
                    response_due_at, resolution_due_at)
                VALUES (?, 'Prioridad de prueba', 'Descripción suficiente de prueba', ?, 'MEDIUM',
                    ?, ?, ?, 120, 1440, ?, ?)
                """, id, state, category, EMPLOYEE, Timestamp.from(CREATED),
                Timestamp.from(CREATED.plusSeconds(7200)),
                Timestamp.from(CREATED.plusSeconds(86400)));
        return id;
    }

    private static MockHttpServletRequestBuilder change(
            UUID id, String priority, String reason, long version, String key) {
        return patch("/api/v1/tickets/" + id + "/priority")
                .header("Idempotency-Key", key).contentType("application/json")
                .content("{\"priority\":\"" + priority + "\",\"reason\":\"" + reason
                        + "\",\"expectedVersion\":" + version + "}");
    }

    private static RequestPostProcessor role(UUID actorId, String role) {
        return jwt().jwt(token -> token.subject(actorId.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
