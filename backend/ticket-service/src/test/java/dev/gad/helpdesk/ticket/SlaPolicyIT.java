package dev.gad.helpdesk.ticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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
class SlaPolicyIT {
    private static final UUID EMPLOYEE = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Container @ServiceConnection
    static PostgreSQLContainer database = new PostgreSQLContainer("postgres:18.7");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void clean() {
        jdbc.update("DELETE FROM idempotency_request");
        jdbc.update("DELETE FROM outbox_event");
        jdbc.update("DELETE FROM ticket_history");
        jdbc.update("DELETE FROM ticket");
        jdbc.update("DELETE FROM category");
        jdbc.update("DELETE FROM sla_policy");
        jdbc.update("""
                INSERT INTO sla_policy (priority, response_minutes, resolution_minutes, updated_at)
                VALUES ('LOW', 240, 2880, CURRENT_TIMESTAMP),
                    ('MEDIUM', 120, 1440, CURRENT_TIMESTAMP),
                    ('HIGH', 60, 480, CURRENT_TIMESTAMP),
                    ('CRITICAL', 15, 120, CURRENT_TIMESTAMP)
                """);
    }

    @Test
    void adminUpdatesPolicyWithoutChangingExistingTicketSnapshot() throws Exception {
        mvc.perform(get("/api/v1/sla-policies").with(role("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].priority").value("LOW"))
                .andExpect(jsonPath("$[3].priority").value("CRITICAL"));
        UUID category = category();
        UUID existing = create(category, "MEDIUM");
        Instant oldDueAt = jdbc.queryForObject("SELECT response_due_at FROM ticket WHERE id = ?",
                (rs, row) -> rs.getTimestamp(1).toInstant(), existing);

        mvc.perform(put("/api/v1/sla-policies/MEDIUM").with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"responseMinutes\":30,\"resolutionMinutes\":240}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.priority").value("MEDIUM"))
                .andExpect(jsonPath("$.responseMinutes").value(30))
                .andExpect(jsonPath("$.resolutionMinutes").value(240))
                .andExpect(jsonPath("$.updatedAt").exists());

        UUID createdLater = create(category, "MEDIUM");
        assertEquals(oldDueAt, jdbc.queryForObject("SELECT response_due_at FROM ticket WHERE id = ?",
                (rs, row) -> rs.getTimestamp(1).toInstant(), existing));
        assertEquals(120, jdbc.queryForObject("SELECT response_sla_minutes FROM ticket WHERE id = ?",
                Integer.class, existing));
        assertEquals(30, jdbc.queryForObject("SELECT response_sla_minutes FROM ticket WHERE id = ?",
                Integer.class, createdLater));
        assertEquals(240, jdbc.queryForObject("SELECT resolution_sla_minutes FROM ticket WHERE id = ?",
                Integer.class, createdLater));
        assertEquals(30L, minutesBetweenCreationAndDue(createdLater));
    }

    @Test
    void invalidDurationsAndNonAdminAreRejectedAndMissingPolicyCanBeRestored() throws Exception {
        mvc.perform(get("/api/v1/sla-policies")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/sla-policies").with(role("EMPLEADO")))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/sla-policies/HIGH").with(role("TECNICO"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"responseMinutes\":1,\"resolutionMinutes\":2}"))
                .andExpect(status().isForbidden());
        for (String body : new String[] {
                "{\"responseMinutes\":0,\"resolutionMinutes\":2}",
                "{\"responseMinutes\":-1,\"resolutionMinutes\":2}",
                "{\"responseMinutes\":1,\"resolutionMinutes\":0}",
                "{\"responseMinutes\":1,\"resolutionMinutes\":-2}",
                "{\"responseMinutes\":30,\"resolutionMinutes\":29}"
        }) {
            mvc.perform(put("/api/v1/sla-policies/HIGH").with(role("ADMIN"))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        assertEquals(60, jdbc.queryForObject(
                "SELECT response_minutes FROM sla_policy WHERE priority = 'HIGH'", Integer.class));

        jdbc.update("DELETE FROM sla_policy WHERE priority = 'HIGH'");
        UUID category = category();
        mvc.perform(post("/api/v1/tickets").with(role("EMPLEADO"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(ticketBody(category, "HIGH")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("MISSING_SLA_POLICY"));
        mvc.perform(put("/api/v1/sla-policies/HIGH").with(role("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"responseMinutes\":20,\"resolutionMinutes\":90}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseMinutes").value(20));
        UUID restored = create(category, "HIGH");
        assertEquals(20L, minutesBetweenCreationAndDue(restored));
    }

    private UUID category() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO category (id, name, active) VALUES (?, ?, true)", id, "SLA-" + id);
        return id;
    }

    private UUID create(UUID category, String priority) throws Exception {
        String response = mvc.perform(post("/api/v1/tickets").with(role("EMPLEADO"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(ticketBody(category, priority)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(response, "$.id"));
    }

    private static String ticketBody(UUID category, String priority) {
        return "{\"title\":\"SLA de prueba\",\"description\":\"Verificar plazo de ticket\","
                + "\"categoryId\":\"" + category + "\",\"priority\":\"" + priority + "\"}";
    }

    private long minutesBetweenCreationAndDue(UUID id) {
        return jdbc.queryForObject("SELECT created_at, response_due_at FROM ticket WHERE id = ?",
                (rs, row) -> Duration.between(rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("response_due_at").toInstant()).toMinutes(), id);
    }

    private static RequestPostProcessor role(String role) {
        return jwt().jwt(token -> token.subject(EMPLOYEE.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
