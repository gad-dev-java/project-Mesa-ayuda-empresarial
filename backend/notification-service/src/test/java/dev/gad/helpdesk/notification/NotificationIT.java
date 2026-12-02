package dev.gad.helpdesk.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.gad.helpdesk.notification.application.service.NotificationService;
import dev.gad.helpdesk.notification.domain.models.TicketEvent;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
@AutoConfigureMockMvc
@Testcontainers
class NotificationIT {
    private static final UUID ALICE = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID BOB = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID OTHER = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");

    @Container @ServiceConnection
    static PostgreSQLContainer database = new PostgreSQLContainer("postgres:18.7");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired NotificationService service;

    @AfterEach
    void clean() {
        jdbc.update("DELETE FROM notification");
        jdbc.update("DELETE FROM processed_event");
    }

    @Test
    void duplicateEventCreatesOneNotificationPerRecipientAndInboxIsPrivate() throws Exception {
        UUID ticketId = UUID.randomUUID();
        TicketEvent event = event("TicketStatusChanged", ticketId, List.of(ALICE, BOB, ALICE));
        service.process(event);
        service.process(event);
        assertEquals(1L, jdbc.queryForObject("SELECT count(*) FROM processed_event", Long.class));
        assertEquals(2L, jdbc.queryForObject("SELECT count(*) FROM notification", Long.class));
        mvc.perform(get("/api/v1/notifications").with(role(ALICE)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].ticketId").value(ticketId.toString()))
                .andExpect(jsonPath("$.items[0].readAt").isEmpty());
        mvc.perform(get("/api/v1/notifications").with(role(OTHER)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        UUID aliceNotification = jdbc.queryForObject(
                "SELECT id FROM notification WHERE recipient_id = ?", UUID.class, ALICE);
        mvc.perform(patch("/api/v1/notifications/" + aliceNotification + "/read").with(role(BOB)))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/v1/notifications/" + aliceNotification + "/read").with(role(ALICE)))
                .andExpect(status().isNoContent());
        Timestamp readAt = jdbc.queryForObject(
                "SELECT read_at FROM notification WHERE id = ?", Timestamp.class, aliceNotification);
        mvc.perform(patch("/api/v1/notifications/" + aliceNotification + "/read").with(role(ALICE)))
                .andExpect(status().isNoContent());
        assertEquals(readAt, jdbc.queryForObject(
                "SELECT read_at FROM notification WHERE id = ?", Timestamp.class, aliceNotification));
        mvc.perform(get("/api/v1/notifications?unreadOnly=true").with(role(ALICE)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/v1/notifications?unreadOnly=true").with(role(BOB)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
    }

    @Test
    void invalidPagingAndMissingAuthenticationAreRejected() throws Exception {
        mvc.perform(get("/api/v1/notifications?page=-1").with(role(ALICE)))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/notifications?size=101").with(role(ALICE)))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/notifications"))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/v1/notifications/" + UUID.randomUUID() + "/read").with(role(ALICE)))
                .andExpect(status().isNotFound());
    }

    @Test
    void internalNoteHasNoEventAndEverySupportedEventTypeCanBeConsumed() {
        for (String type : List.of("TicketCreated", "TicketAssigned", "TicketStatusChanged",
                "PublicCommentAdded", "TicketSlaBreached")) {
            service.process(event(type, UUID.randomUUID(), List.of(ALICE)));
        }
        assertEquals(5L, jdbc.queryForObject("SELECT count(*) FROM notification", Long.class));
        assertEquals(0L, jdbc.queryForObject(
                "SELECT count(*) FROM notification WHERE type = 'InternalCommentAdded'", Long.class));
    }

    @Test
    void slaAlertsDistinguishResponseAndResolution() throws Exception {
        UUID ticketId = UUID.randomUUID();
        service.process(slaEvent(ticketId, "FIRST_RESPONSE"));
        service.process(slaEvent(ticketId, "RESOLUTION"));
        mvc.perform(get("/api/v1/notifications").with(role(ALICE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].text").value("Venció el plazo de resolución"))
                .andExpect(jsonPath("$.items[1].text").value("Venció el plazo de primera respuesta"));
        mvc.perform(get("/api/v1/notifications").with(role(BOB)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void databaseFailureRollsBackProcessedMarker() {
        jdbc.execute("""
                CREATE FUNCTION hu08_block_notification() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN RAISE EXCEPTION 'blocked'; END $$
                """);
        jdbc.execute("""
                CREATE TRIGGER hu08_block_notification_trigger BEFORE INSERT ON notification
                FOR EACH ROW EXECUTE FUNCTION hu08_block_notification()
                """);
        try {
            assertThrows(RuntimeException.class, () -> service.process(
                    event("TicketCreated", UUID.randomUUID(), List.of(ALICE))));
        } finally {
            jdbc.execute("DROP TRIGGER hu08_block_notification_trigger ON notification");
            jdbc.execute("DROP FUNCTION hu08_block_notification()");
        }
        assertEquals(0L, jdbc.queryForObject("SELECT count(*) FROM processed_event", Long.class));
        assertNull(jdbc.queryForObject("SELECT max(read_at) FROM notification", Timestamp.class));
    }

    private static TicketEvent event(String type, UUID ticketId, List<UUID> recipients) {
        return new TicketEvent(UUID.randomUUID(), 1, type, Instant.now(), ticketId,
                ALICE, recipients, type.equals("TicketSlaBreached")
                        ? Map.of("kind", "FIRST_RESPONSE", "dueAt", Instant.now().toString()) : Map.of());
    }

    private static TicketEvent slaEvent(UUID ticketId, String kind) {
        return new TicketEvent(UUID.randomUUID(), 1, "TicketSlaBreached", Instant.now(), ticketId,
                null, List.of(ALICE), Map.of("kind", kind, "dueAt", Instant.now().toString()));
    }

    private static RequestPostProcessor role(UUID userId) {
        return jwt().jwt(token -> token.subject(userId.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_EMPLEADO"));
    }
}
