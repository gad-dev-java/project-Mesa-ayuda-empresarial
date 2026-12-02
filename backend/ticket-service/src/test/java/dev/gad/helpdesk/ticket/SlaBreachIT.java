package dev.gad.helpdesk.ticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.gad.helpdesk.ticket.application.port.in.DetectSlaBreachesUseCase;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Import(SlaBreachIT.FixedClock.class)
class SlaBreachIT {
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");
    private static final UUID EMPLOYEE = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID TECHNICIAN = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID OTHER = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    @Container @ServiceConnection
    static PostgreSQLContainer database = new PostgreSQLContainer("postgres:18.7");

    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired DetectSlaBreachesUseCase detector;

    @TestConfiguration
    static class FixedClock {
        @Bean @Primary
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @AfterEach
    void clean() {
        jdbc.update("DELETE FROM outbox_event");
        jdbc.update("DELETE FROM ticket_history");
        jdbc.update("DELETE FROM ticket");
        jdbc.update("DELETE FROM category");
    }

    @Test
    void recordsEachKindOnceWithHistoryOutboxAndAuthorizedList() throws Exception {
        UUID category = category();
        UUID overdue = ticket(category, TECHNICIAN, "WAITING_FOR_USER",
                NOW.minusSeconds(120), NOW.minusSeconds(60), null, null);
        UUID onTime = ticket(category, null, "RESOLVED",
                NOW.minusSeconds(120), NOW.minusSeconds(60),
                NOW.minusSeconds(121), NOW.minusSeconds(61));
        assertEquals(2, detector.detectDue());
        assertEquals(0, detector.detectDue());

        assertEquals(2L, count("SELECT count(*) FROM ticket_history WHERE ticket_id = ? AND action = 'SLA_BREACHED'", overdue));
        assertEquals(2L, count("SELECT count(*) FROM outbox_event WHERE ticket_id = ? AND event_type = 'TicketSlaBreached'", overdue));
        assertEquals(0L, count("SELECT count(*) FROM outbox_event WHERE ticket_id = ?", onTime));
        assertEquals(2L, count("SELECT count(*) FROM ticket_history WHERE ticket_id = ? AND actor_id = ?",
                overdue, new UUID(0, 0)));
        assertEquals(1L, count("SELECT count(*) FROM outbox_event WHERE ticket_id = ? AND payload->'data'->>'kind' = 'FIRST_RESPONSE'", overdue));
        assertEquals(1L, count("SELECT count(*) FROM outbox_event WHERE ticket_id = ? AND payload->'data'->>'kind' = 'RESOLUTION'", overdue));
        assertEquals(2L, count("SELECT count(*) FROM outbox_event WHERE ticket_id = ? AND payload->'recipientUserIds' @> ?::jsonb",
                overdue, "[\"" + TECHNICIAN + "\"]"));

        mvc.perform(get("/api/v1/tickets?breached=true").with(role(TECHNICIAN, "TECNICO")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(overdue.toString()))
                .andExpect(jsonPath("$.items[0].responseBreached").value(true))
                .andExpect(jsonPath("$.items[0].resolutionBreached").value(true));
        mvc.perform(get("/api/v1/tickets?breached=true").with(role(OTHER, "TECNICO")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/v1/tickets?breached=true").with(role(OTHER, "ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/v1/tickets/" + overdue).with(role(EMPLOYEE, "EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history[2].action").value("SLA_BREACHED"));
    }

    @Test
    void recordsLateResponseWithoutFalseResolutionBreachAndAllowsEmptyRecipients() {
        UUID category = category();
        UUID ticket = ticket(category, null, "RESOLVED",
                NOW.minusSeconds(120), NOW.minusSeconds(60),
                NOW.minusSeconds(30), NOW.minusSeconds(61));
        assertEquals(1, detector.detectDue());
        assertEquals(0, detector.detectDue());
        assertEquals(1L, count("SELECT count(*) FROM ticket WHERE id = ? AND response_breached = TRUE AND resolution_breached = FALSE", ticket));
        assertEquals(1L, count("SELECT count(*) FROM outbox_event WHERE ticket_id = ? AND payload->'recipientUserIds' = '[]'::jsonb AND payload->>'actorUserId' IS NULL", ticket));
    }

    @Test
    void outboxFailureRollsBackFlagAndHistorySoNextRunCanRetry() {
        UUID ticket = ticket(category(), TECHNICIAN, "WAITING_FOR_USER",
                NOW.minusSeconds(120), NOW.plusSeconds(60), null, null);
        jdbc.execute("""
                CREATE FUNCTION hu11_block_outbox() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN RAISE EXCEPTION 'blocked'; END $$
                """);
        jdbc.execute("""
                CREATE TRIGGER hu11_block_outbox_trigger BEFORE INSERT ON outbox_event
                FOR EACH ROW EXECUTE FUNCTION hu11_block_outbox()
                """);
        try {
            assertThrows(RuntimeException.class, detector::detectDue);
        } finally {
            jdbc.execute("DROP TRIGGER hu11_block_outbox_trigger ON outbox_event");
            jdbc.execute("DROP FUNCTION hu11_block_outbox()");
        }
        assertEquals(1L, count("SELECT count(*) FROM ticket WHERE id = ? AND response_breached = FALSE", ticket));
        assertEquals(0L, count("SELECT count(*) FROM ticket_history WHERE ticket_id = ? AND action = 'SLA_BREACHED'", ticket));
        assertEquals(1, detector.detectDue());
        assertEquals(1L, count("SELECT count(*) FROM outbox_event WHERE ticket_id = ?", ticket));
    }

    private UUID category() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO category (id, name, active) VALUES (?, ?, true)", id, "SLA-" + id);
        return id;
    }

    private UUID ticket(UUID category, UUID assignee, String status, Instant responseDue,
            Instant resolutionDue, Instant responded, Instant resolved) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO ticket (id, title, description, status, priority, category_id,
                    requester_id, assignee_id, created_at, response_sla_minutes,
                    resolution_sla_minutes, response_due_at, resolution_due_at,
                    first_responded_at, resolved_at)
                VALUES (?, 'SLA de prueba', 'Verificar incumplimiento de ticket', ?, 'HIGH', ?,
                    ?, ?, ?, 1, 2, ?, ?, ?, ?)
                """, id, status, category, EMPLOYEE, assignee, Timestamp.from(NOW.minusSeconds(180)),
                Timestamp.from(responseDue), Timestamp.from(resolutionDue), timestamp(responded), timestamp(resolved));
        jdbc.update("""
                INSERT INTO ticket_history (id, ticket_id, actor_id, action, new_value, created_at)
                VALUES (?, ?, ?, 'CREATED', 'NEW', ?)
                """, UUID.randomUUID(), id, EMPLOYEE, Timestamp.from(NOW.minusSeconds(180)));
        return id;
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    private static RequestPostProcessor role(UUID userId, String role) {
        return jwt().jwt(token -> token.subject(userId.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
