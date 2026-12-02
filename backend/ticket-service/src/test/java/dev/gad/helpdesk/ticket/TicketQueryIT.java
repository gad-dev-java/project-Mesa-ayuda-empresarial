package dev.gad.helpdesk.ticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class TicketQueryIT {
    private static final UUID ALICE = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID BOB = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID TECHNICIAN = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    private static final UUID ADMIN = UUID.fromString("dddddddd-dddd-dddd-dddd-dddddddddddd");

    @Container @ServiceConnection
    static PostgreSQLContainer database = new PostgreSQLContainer("postgres:18.7");

    @Autowired MockMvc mvc;

    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void cleanDatabase() {
        jdbc.update("DELETE FROM ticket_history");
        jdbc.update("DELETE FROM ticket");
        jdbc.update("DELETE FROM category");
    }

    @Test
    void scopesListAndDetailByRoleWithoutRevealingForeignTicket() throws Exception {
        UUID category = category();
        UUID own = ticket("Mi impresora", ALICE, null, category, "MEDIUM", "NEW", 1);
        UUID assigned = ticket("Red caída", BOB, TECHNICIAN, category, "HIGH", "ASSIGNED", 2);
        UUID foreign = ticket("Equipo lento", BOB, null, category, "LOW", "NEW", 3);

        mvc.perform(get("/api/v1/tickets").with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(own.toString()));
        mvc.perform(get("/api/v1/tickets").with(role(TECHNICIAN, "TECNICO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(assigned.toString()));
        mvc.perform(get("/api/v1/tickets").with(role(ADMIN, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3));
        mvc.perform(get("/api/v1/tickets").with(role(BOB, "EMPLEADO", "TECNICO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        mvc.perform(get("/api/v1/tickets/" + own).with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history[0].action").value("CREATED"))
                .andExpect(jsonPath("$.comments.length()").value(0))
                .andExpect(jsonPath("$.attachments.length()").value(0));
        mvc.perform(get("/api/v1/tickets/" + assigned).with(role(TECHNICIAN, "TECNICO")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/tickets/" + foreign).with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mvc.perform(get("/api/v1/tickets/" + UUID.randomUUID()).with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void filtersPaginatesAndEscapesSearchMetacharacters() throws Exception {
        UUID hardware = category();
        UUID network = category();
        UUID first = ticket("Error 100% disco", ALICE, null, hardware, "HIGH", "NEW", 1);
        UUID second = ticket("Error de red", ALICE, null, network, "MEDIUM", "ASSIGNED", 2);
        jdbc.update("UPDATE ticket SET description = ? WHERE id = ?",
                "Falla exclusiva del enlace de fibra", second);
        UUID third = ticket("Error de impresora", ALICE, null, hardware, "HIGH", "NEW", 3);
        ticket("Error ajeno", BOB, null, hardware, "HIGH", "NEW", 4);

        mvc.perform(get("/api/v1/tickets?page=0&size=1").with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[0].id").value(third.toString()));
        mvc.perform(get("/api/v1/tickets?page=1&size=1").with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(second.toString()));
        mvc.perform(get("/api/v1/tickets?page=8&size=1").with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.total").value(3));
        mvc.perform(get("/api/v1/tickets?status=NEW&priority=HIGH&categoryId=" + hardware)
                        .with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
        mvc.perform(get("/api/v1/tickets").param("q", "100%")
                        .with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(first.toString()));
        mvc.perform(get("/api/v1/tickets?q=impresora").with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/v1/tickets?q=fibra").with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(second.toString()));
    }

    @Test
    void readsChronologicalHistoryWithoutExposingInternalEntriesOrMutationEndpoint() throws Exception {
        UUID category = category();
        UUID id = ticket("Historial", ALICE, TECHNICIAN, category, "HIGH", "IN_PROGRESS", 1);
        Instant start = Instant.parse("2026-01-01T00:01:00Z");
        history(id, TECHNICIAN, "INTERNAL_NOTE_ADDED", null, UUID.randomUUID().toString(), null,
                start.plusSeconds(7));
        history(id, UUID.fromString("00000000-0000-0000-0000-000000000000"), "SLA_BREACHED",
                null, "RESOLUTION", null, start.plusSeconds(6));
        history(id, TECHNICIAN, "FIRST_RESPONSE", null, UUID.randomUUID().toString(), null,
                start.plusSeconds(5));
        history(id, TECHNICIAN, "STATUS_CHANGED", "ASSIGNED", "IN_PROGRESS", null,
                start.plusSeconds(4));
        history(id, ADMIN, "PRIORITY_CHANGED", "MEDIUM", "HIGH", "Impacto mayor",
                start.plusSeconds(3));
        history(id, ADMIN, "ASSIGNED", null, TECHNICIAN.toString(), null,
                start.plusSeconds(2));

        mvc.perform(get("/api/v1/tickets/" + id).with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history.length()").value(6))
                .andExpect(jsonPath("$.history[0].action").value("CREATED"))
                .andExpect(jsonPath("$.history[1].action").value("ASSIGNED"))
                .andExpect(jsonPath("$.history[2].action").value("PRIORITY_CHANGED"))
                .andExpect(jsonPath("$.history[2].reason").value("Impacto mayor"))
                .andExpect(jsonPath("$.history[3].action").value("STATUS_CHANGED"))
                .andExpect(jsonPath("$.history[4].action").value("FIRST_RESPONSE"))
                .andExpect(jsonPath("$.history[5].action").value("SLA_BREACHED"));
        mvc.perform(get("/api/v1/tickets/" + id).with(role(TECHNICIAN, "TECNICO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.history.length()").value(7))
                .andExpect(jsonPath("$.history[6].action").value("INTERNAL_NOTE_ADDED"));
        mvc.perform(get("/api/v1/tickets/" + id).with(role(BOB, "EMPLEADO")))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/tickets/" + id + "/history/" + UUID.randomUUID())
                        .with(role(ADMIN, "ADMIN")))
                .andExpect(status().isNotFound());
        assertEquals(7L, jdbc.queryForObject(
                "SELECT count(*) FROM ticket_history WHERE ticket_id = ?", Long.class, id));
    }

    @Test
    void invalidParametersAndMissingAuthenticationReturnClientErrors() throws Exception {
        mvc.perform(get("/api/v1/tickets"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/tickets?page=-1").with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/tickets?size=0").with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/tickets?size=101").with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/tickets?status=INVALID").with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/tickets?categoryId=bad").with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/tickets?q=" + "x".repeat(101)).with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/tickets/not-a-uuid").with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/tickets").with(role(ALICE)))
                .andExpect(status().isForbidden());
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM ticket", Long.class));
    }

    private UUID category() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO category (id, name, active) VALUES (?, ?, true)", id, "Category-" + id);
        return id;
    }

    private void history(UUID ticketId, UUID actor, String action, String oldValue, String newValue,
            String reason, Instant createdAt) {
        jdbc.update("""
                INSERT INTO ticket_history
                    (id, ticket_id, actor_id, action, old_value, new_value, reason, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), ticketId, actor, action, oldValue, newValue, reason,
                Timestamp.from(createdAt));
    }

    private UUID ticket(
            String title, UUID requester, UUID assignee, UUID category, String priority,
            String status, int minute) {
        UUID id = UUID.randomUUID();
        Instant created = Instant.parse("2026-01-01T00:00:00Z").plusSeconds(minute * 60L);
        jdbc.update(
                """
                INSERT INTO ticket (id, title, description, status, priority, category_id,
                    requester_id, assignee_id, created_at, response_sla_minutes,
                    resolution_sla_minutes, response_due_at, resolution_due_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 60, 480, ?, ?)
                """,
                id, title, "Descripción de prueba para búsqueda", status, priority, category,
                requester, assignee, Timestamp.from(created),
                Timestamp.from(created.plusSeconds(3600)),
                Timestamp.from(created.plusSeconds(28800)));
        jdbc.update(
                """
                INSERT INTO ticket_history (id, ticket_id, actor_id, action, new_value, created_at)
                VALUES (?, ?, ?, 'CREATED', ?, ?)
                """,
                UUID.randomUUID(), id, requester, status, Timestamp.from(created));
        return id;
    }

    private static RequestPostProcessor role(UUID actorId, String... roles) {
        return jwt().jwt(token -> token.subject(actorId.toString()))
                .authorities(java.util.Arrays.stream(roles)
                        .map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role))
                        .toList());
    }
}
