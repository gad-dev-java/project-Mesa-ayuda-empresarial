package dev.gad.helpdesk.ticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class MetricsIT {
    private static final UUID USER = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final String URL = "/api/v1/metrics/overview?from=2026-01-01&to=2026-01-31";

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

    @AfterEach
    void clean() {
        jdbc.update("DELETE FROM outbox_event");
        jdbc.update("DELETE FROM ticket_history");
        jdbc.update("DELETE FROM ticket");
        jdbc.update("DELETE FROM category");
    }

    @Test
    void emptyRangeHasZeroesNullAverageAndAdminOnlyAccess() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(get(URL).with(role("TECNICO"))).andExpect(status().isForbidden());
        mvc.perform(get(URL).with(role("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.byStatus.NEW").value(0))
                .andExpect(jsonPath("$.byStatus.CLOSED").value(0))
                .andExpect(jsonPath("$.byPriority.HIGH").value(0))
                .andExpect(jsonPath("$.byPriority.CRITICAL").value(0))
                .andExpect(jsonPath("$.responseBreached").value(0))
                .andExpect(jsonPath("$.resolutionBreached").value(0))
                .andExpect(jsonPath("$.averageResolutionMinutes").value((Object) null))
                .andExpect(jsonPath("$.calculatedAt").exists());
        mvc.perform(get("/api/v1/metrics/overview?from=2026-02-01&to=2026-01-01")
                        .with(role("ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_METRICS_RANGE"));
        mvc.perform(get("/api/v1/metrics/overview?from=bad&to=2026-01-01")
                        .with(role("ADMIN")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cacheUsesRevisionAfterCreateStatusPriorityAndBreachChanges() throws Exception {
        UUID category = category();
        UUID resolved = ticket(category, "HIGH", "RESOLVED", "2026-01-01T00:00:00Z",
                "2026-01-01T01:00:00Z");
        ticket(category, "LOW", "NEW", "2026-02-01T00:00:00Z", null);
        String first = overview();
        assertEquals(1, number(first, "$.total").intValue());
        assertEquals(1, number(first, "$.byStatus.RESOLVED").intValue());
        assertEquals(1, number(first, "$.byPriority.HIGH").intValue());
        assertEquals(60.0, number(first, "$.averageResolutionMinutes").doubleValue());
        assertEquals((String) JsonPath.read(first, "$.calculatedAt"),
                (String) JsonPath.read(overview(), "$.calculatedAt"));

        UUID newTicket = ticket(category, "MEDIUM", "NEW", "2026-01-02T00:00:00Z", null);
        assertEquals(2, number(overview(), "$.total").intValue());
        jdbc.update("UPDATE ticket SET status = 'RESOLVED', resolved_at = ? WHERE id = ?",
                Timestamp.from(Instant.parse("2026-01-02T00:30:00Z")), newTicket);
        String afterStatus = overview();
        assertEquals(2, number(afterStatus, "$.byStatus.RESOLVED").intValue());
        assertEquals(45.0, number(afterStatus, "$.averageResolutionMinutes").doubleValue());
        jdbc.update("UPDATE ticket SET priority = 'CRITICAL' WHERE id = ?", resolved);
        assertEquals(1, number(overview(), "$.byPriority.CRITICAL").intValue());
        jdbc.update("UPDATE ticket SET response_breached = TRUE, resolution_breached = TRUE WHERE id = ?",
                resolved);
        String afterBreach = overview();
        assertEquals(1, number(afterBreach, "$.responseBreached").intValue());
        assertEquals(1, number(afterBreach, "$.resolutionBreached").intValue());
    }

    private String overview() throws Exception {
        return mvc.perform(get(URL).with(role("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static Number number(String json, String path) {
        return JsonPath.read(json, path);
    }

    private UUID category() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO category (id, name, active) VALUES (?, ?, true)", id, "Metrics-" + id);
        return id;
    }

    private UUID ticket(UUID category, String priority, String status, String created, String resolved) {
        UUID id = UUID.randomUUID();
        Instant createdAt = Instant.parse(created);
        jdbc.update("""
                INSERT INTO ticket (id, title, description, status, priority, category_id,
                    requester_id, created_at, response_sla_minutes, resolution_sla_minutes,
                    response_due_at, resolution_due_at, resolved_at)
                VALUES (?, 'Métrica de prueba', 'Descripción de métricas', ?, ?, ?,
                    ?, ?, 60, 480, ?, ?, ?)
                """, id, status, priority, category, USER, Timestamp.from(createdAt),
                Timestamp.from(createdAt.plusSeconds(3600)),
                Timestamp.from(createdAt.plusSeconds(28800)),
                resolved == null ? null : Timestamp.from(Instant.parse(resolved)));
        return id;
    }

    private static RequestPostProcessor role(String role) {
        return jwt().jwt(token -> token.subject(USER.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
