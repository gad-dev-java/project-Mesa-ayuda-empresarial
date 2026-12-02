package dev.gad.helpdesk.ticket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.gad.helpdesk.ticket.application.dto.StoredObjectMetadata;
import dev.gad.helpdesk.ticket.application.dto.TemporaryUrl;
import dev.gad.helpdesk.ticket.application.exception.AttachmentFailure;
import dev.gad.helpdesk.ticket.application.port.out.AttachmentObjectPort;
import java.net.URI;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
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
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AttachmentIT {
    private static final UUID ALICE = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID BOB = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    private static final UUID TECH = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
    @Container @ServiceConnection
    static PostgreSQLContainer database = new PostgreSQLContainer("postgres:18.7");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @MockitoBean AttachmentObjectPort objects;

    @AfterEach
    void clean() {
        jdbc.update("DELETE FROM attachment");
        jdbc.update("DELETE FROM ticket_history");
        jdbc.update("DELETE FROM ticket_comment");
        jdbc.update("DELETE FROM ticket");
        jdbc.update("DELETE FROM category");
    }

    @Test
    void pendingIsHiddenAndOnlyParticipantsCanDownloadReadyObject() throws Exception {
        UUID ticket = ticket();
        mockUpload();
        String id = presign(ticket, ALICE, "image/png", 3);
        mvc.perform(get("/api/v1/tickets/" + ticket).with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.attachments.length()").value(0));
        mvc.perform(post(path(ticket, id, "complete")).with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isConflict());
        when(objects.headOriginal(anyString()))
                .thenReturn(Optional.of(new StoredObjectMetadata(3, "image/png")));
        when(objects.matchesSignature(anyString(), anyString())).thenReturn(true);
        mvc.perform(post(path(ticket, id, "complete")).with(role(BOB, "EMPLEADO")))
                .andExpect(status().isNotFound());
        mvc.perform(post(path(ticket, id, "complete")).with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.state").value("READY"));
        mvc.perform(post(path(ticket, id, "complete")).with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk());
        when(objects.presignThumbnailIfExists(anyString(), any(), any()))
                .thenThrow(AttachmentFailure.storageUnavailable());
        mvc.perform(get("/api/v1/tickets/" + ticket).with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.attachments.length()").value(1))
                .andExpect(jsonPath("$.attachments[0].thumbnailAvailable").value(false));
        when(objects.presignDownload(anyString(), any(), any()))
                .thenReturn(new TemporaryUrl(URI.create("http://localhost:8333/original"), Map.of(),
                        Instant.now().plusSeconds(120)));
        mvc.perform(get(path(ticket, id, "download-url")).with(role(BOB, "EMPLEADO")))
                .andExpect(status().isNotFound());
        mvc.perform(get(path(ticket, id, "download-url")).with(role(TECH, "TECNICO")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.downloadUrl").exists());
        mvc.perform(get(path(ticket, id, "download-url")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsInvalidContentLimitAndExpiredReservation() throws Exception {
        UUID ticket = ticket();
        mockUpload();
        mvc.perform(post("/api/v1/tickets/" + ticket + "/attachments/presign")
                        .with(role(ALICE, "EMPLEADO")).contentType("application/json")
                        .content("{\"fileName\":\"bad.exe\",\"contentType\":\"application/octet-stream\",\"sizeBytes\":10}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(post("/api/v1/tickets/" + ticket + "/attachments/presign")
                        .with(role(ALICE, "EMPLEADO")).contentType("application/json")
                        .content("{\"fileName\":\"large.png\",\"contentType\":\"image/png\",\"sizeBytes\":10485761}"))
                .andExpect(status().isUnprocessableContent());
        String first = presign(ticket, ALICE, "image/png", 3);
        when(objects.headOriginal(anyString()))
                .thenReturn(Optional.of(new StoredObjectMetadata(4, "image/png")));
        mvc.perform(post(path(ticket, first, "complete")).with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isUnprocessableContent());
        verify(objects).deleteOriginal(anyString());
        assertEquals("REJECTED", jdbc.queryForObject("SELECT state FROM attachment WHERE id = ?",
                String.class, UUID.fromString(first)));
        for (int i = 0; i < 5; i++) presign(ticket, ALICE, "application/pdf", 3);
        mvc.perform(post("/api/v1/tickets/" + ticket + "/attachments/presign")
                        .with(role(ALICE, "EMPLEADO")).contentType("application/json")
                        .content("{\"fileName\":\"six.pdf\",\"contentType\":\"application/pdf\",\"sizeBytes\":3}"))
                .andExpect(status().isUnprocessableContent());
        jdbc.update("UPDATE attachment SET upload_expires_at = ? WHERE ticket_id = ? AND state = 'PENDING'",
                Timestamp.from(Instant.now().minusSeconds(1)), ticket);
        String expired = jdbc.queryForObject("SELECT id FROM attachment WHERE state = 'PENDING' LIMIT 1",
                UUID.class).toString();
        mvc.perform(post(path(ticket, expired, "complete")).with(role(ALICE, "EMPLEADO")))
                .andExpect(status().isConflict());
        presign(ticket, ALICE, "application/pdf", 3);
    }

    private void mockUpload() {
        when(objects.presignUpload(anyString(), anyString(), any(), any()))
                .thenAnswer(invocation -> new TemporaryUrl(URI.create("http://localhost:8333/upload"),
                        Map.of("Content-Type", invocation.getArgument(1)), Instant.now().plusSeconds(300)));
    }

    private String presign(UUID ticket, UUID actor, String type, int size) throws Exception {
        String body = json.writeValueAsString(Map.of("fileName", "proof.bin",
                "contentType", type, "sizeBytes", size));
        var result = mvc.perform(post("/api/v1/tickets/" + ticket + "/attachments/presign")
                        .with(role(actor, "EMPLEADO")).contentType("application/json").content(body))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("attachmentId").asText();
    }

    private UUID ticket() {
        UUID category = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        jdbc.update("INSERT INTO category (id, name, active) VALUES (?, ?, true)",
                category, "Category-" + category);
        jdbc.update("""
                INSERT INTO ticket (id, title, description, status, priority, category_id,
                    requester_id, assignee_id, created_at, response_sla_minutes,
                    resolution_sla_minutes, response_due_at, resolution_due_at)
                VALUES (?, 'Attachment test', 'Descripción suficiente de prueba', 'ASSIGNED', 'MEDIUM',
                    ?, ?, ?, ?, 120, 1440, ?, ?)
                """, id, category, ALICE, TECH, Timestamp.from(now),
                Timestamp.from(now.plusSeconds(7200)), Timestamp.from(now.plusSeconds(86400)));
        return id;
    }

    private static String path(UUID ticket, String id, String operation) {
        return "/api/v1/tickets/" + ticket + "/attachments/" + id + "/" + operation;
    }

    private static RequestPostProcessor role(UUID actor, String role) {
        return jwt().jwt(token -> token.subject(actor.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
