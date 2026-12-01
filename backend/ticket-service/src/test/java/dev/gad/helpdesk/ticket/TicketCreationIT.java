package dev.gad.helpdesk.ticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;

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

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class TicketCreationIT {
    private static final UUID EMPLOYEE = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Container @ServiceConnection
    static PostgreSQLContainer database = new PostgreSQLContainer("postgres:18.7");

    @Autowired MockMvc mvc;

    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void cleanDatabase() {
        jdbc.update("DELETE FROM idempotency_request");
        jdbc.update("DELETE FROM outbox_event");
        jdbc.update("DELETE FROM ticket_history");
        jdbc.update("DELETE FROM ticket");
        jdbc.update("DELETE FROM category");
        jdbc.update(
                """
                INSERT INTO sla_policy (priority, response_minutes, resolution_minutes, updated_at)
                VALUES ('MEDIUM', 120, 1440, CURRENT_TIMESTAMP)
                ON CONFLICT (priority) DO UPDATE SET
                  response_minutes = EXCLUDED.response_minutes,
                  resolution_minutes = EXCLUDED.resolution_minutes,
                  updated_at = EXCLUDED.updated_at
                """);
    }

    @Test
    void createsTicketHistoryAndOutboxInOneTransactionWithSlaSnapshot() throws Exception {
        UUID category = category(true);
        String response = create(category, "ticket-key-123", "La impresora no funciona");
        UUID ticketId = UUID.fromString(JsonPath.read(response, "$.id"));

        assertEquals("NEW", JsonPath.read(response, "$.status"));
        assertEquals(EMPLOYEE.toString(), JsonPath.read(response, "$.requesterId"));
        assertEquals("CREATED", JsonPath.read(response, "$.history[0].action"));
        assertEquals(1, count("ticket"));
        assertEquals(1, count("ticket_history"));
        assertEquals(1, count("outbox_event"));
        assertEquals(1, count("idempotency_request"));
        assertEquals(
                Integer.valueOf(120),
                jdbc.queryForObject(
                        "SELECT response_sla_minutes FROM ticket WHERE id = ?",
                        Integer.class,
                        ticketId));
        assertEquals(
                Long.valueOf(120),
                jdbc.queryForObject(
                        "SELECT created_at, response_due_at FROM ticket WHERE id = ?",
                        (rs, row) ->
                                Duration.between(
                                                rs.getTimestamp("created_at").toInstant(),
                                                rs.getTimestamp("response_due_at").toInstant())
                                        .toMinutes(),
                        ticketId));
        String event =
                jdbc.queryForObject(
                        "SELECT payload::text FROM outbox_event WHERE ticket_id = ?",
                        String.class,
                        ticketId);
        assertEquals("TicketCreated", JsonPath.read(event, "$.eventType"));
        assertEquals(Integer.valueOf(1), JsonPath.read(event, "$.schemaVersion"));
        assertTrue(JsonPath.read(event, "$.eventId") instanceof String);
        assertTrue(JsonPath.read(event, "$.occurredAt") instanceof String);
        assertEquals(ticketId.toString(), JsonPath.read(event, "$.ticketId"));
        assertEquals(EMPLOYEE.toString(), JsonPath.read(event, "$.recipientUserIds[0]"));
        assertTrue(event.contains("La impresora no funciona"));
    }

    @Test
    void retryReturnsSameTicketAndChangedPayloadConflicts() throws Exception {
        UUID category = category(true);
        String first = create(category, "retry-key-123", "La impresora no funciona");
        String second = create(category, "retry-key-123", "La impresora no funciona");
        assertEquals((String) JsonPath.read(first, "$.id"), (String) JsonPath.read(second, "$.id"));
        assertEquals(first, second);
        mvc.perform(
                        post("/api/v1/tickets")
                                .with(role("EMPLEADO"))
                                .header("Idempotency-Key", "retry-key-123")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body(category, "Otra impresora no funciona")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
        assertEquals(1, count("ticket"));
        assertEquals(1, count("ticket_history"));
        assertEquals(1, count("outbox_event"));
    }

    @Test
    void concurrentRetriesCreateOnlyOneTicket() throws Exception {
        UUID category = category(true);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<String> request =
                () -> {
                    ready.countDown();
                    start.await();
                    return create(category, "concurrent-key-123", "La impresora no funciona");
                };
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(request);
            var second = executor.submit(request);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(
                    (String) JsonPath.read(first.get(20, TimeUnit.SECONDS), "$.id"),
                    (String) JsonPath.read(second.get(20, TimeUnit.SECONDS), "$.id"));
        }
        assertEquals(1, count("ticket"));
        assertEquals(1, count("ticket_history"));
        assertEquals(1, count("outbox_event"));
    }

    @Test
    void outboxWriteFailureRollsBackTicketHistoryAndIdempotency() {
        UUID category = category(true);
        jdbc.execute("ALTER TABLE outbox_event ADD CONSTRAINT reject_hu03_outbox CHECK (false)");
        try {
            assertThrows(
                    Exception.class,
                    () -> create(category, "rollback-key-123", "La impresora no funciona"));
            assertEquals(0, count("ticket"));
            assertEquals(0, count("ticket_history"));
            assertEquals(0, count("outbox_event"));
            assertEquals(0, count("idempotency_request"));
        } finally {
            jdbc.execute("ALTER TABLE outbox_event DROP CONSTRAINT reject_hu03_outbox");
        }
    }

    @Test
    void rejectsInvalidInputPermissionsAndInactiveCategory() throws Exception {
        UUID active = category(true);
        UUID inactive = category(false);
        mvc.perform(
                        post("/api/v1/tickets")
                                .header("Idempotency-Key", "valid-key-123")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body(active, "La impresora no funciona")))
                .andExpect(status().isUnauthorized());
        mvc.perform(
                        post("/api/v1/tickets")
                                .with(role("TECNICO"))
                                .header("Idempotency-Key", "valid-key-123")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body(active, "La impresora no funciona")))
                .andExpect(status().isForbidden());
        mvc.perform(
                        post("/api/v1/tickets")
                                .with(role("EMPLEADO"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body(active, "La impresora no funciona")))
                .andExpect(status().isBadRequest());
        mvc.perform(
                        post("/api/v1/tickets")
                                .with(role("EMPLEADO"))
                                .header("Idempotency-Key", "valid-key-123")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body(active, "Mal")))
                .andExpect(status().isBadRequest());
        mvc.perform(
                        post("/api/v1/tickets")
                                .with(role("EMPLEADO"))
                                .header("Idempotency-Key", "valid-key-123")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"title\":\"La impresora no funciona\",\"description\":\"Breve\",\"categoryId\":\""
                                                + active
                                                + "\",\"priority\":\"MEDIUM\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(
                        post("/api/v1/tickets")
                                .with(role("EMPLEADO"))
                                .header("Idempotency-Key", "valid-key-123")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body(UUID.randomUUID(), "La impresora no funciona")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CATEGORY"));
        mvc.perform(
                        post("/api/v1/tickets")
                                .with(role("EMPLEADO"))
                                .header("Idempotency-Key", "valid-key-123")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body(inactive, "La impresora no funciona")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("INACTIVE_CATEGORY"));
        assertEquals(0, count("ticket"));
        assertEquals(0, count("idempotency_request"));
    }

    @Test
    void missingSlaPolicyRollsBackIdempotencyAndAllWrites() throws Exception {
        UUID category = category(true);
        jdbc.update("DELETE FROM sla_policy WHERE priority = 'MEDIUM'");
        mvc.perform(
                        post("/api/v1/tickets")
                                .with(role("EMPLEADO"))
                                .header("Idempotency-Key", "missing-sla-123")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body(category, "La impresora no funciona")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("MISSING_SLA_POLICY"));
        assertEquals(0, count("ticket"));
        assertEquals(0, count("ticket_history"));
        assertEquals(0, count("outbox_event"));
        assertEquals(0, count("idempotency_request"));
    }

    private String create(UUID category, String key, String title) throws Exception {
        return mvc.perform(
                        post("/api/v1/tickets")
                                .with(role("EMPLEADO"))
                                .header("Idempotency-Key", key)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body(category, title)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private UUID category(boolean active) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO category (id, name, active) VALUES (?, ?, ?)",
                id,
                "Category-" + id,
                active);
        return id;
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private static String body(UUID category, String title) {
        return "{\"title\":\""
                + title
                + "\",\"description\":\"No puedo imprimir desde mi equipo\",\"categoryId\":\""
                + category
                + "\",\"priority\":\"MEDIUM\"}";
    }

    private static RequestPostProcessor role(String role) {
        return jwt().jwt(token -> token.subject(EMPLOYEE.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
