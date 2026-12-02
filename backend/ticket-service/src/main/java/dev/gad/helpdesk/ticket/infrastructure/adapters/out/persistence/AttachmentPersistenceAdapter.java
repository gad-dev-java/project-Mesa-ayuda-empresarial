package dev.gad.helpdesk.ticket.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.ticket.application.dto.TicketAttachmentAccess;
import dev.gad.helpdesk.ticket.application.port.out.AttachmentStorePort;
import dev.gad.helpdesk.ticket.domain.models.Attachment;
import dev.gad.helpdesk.ticket.domain.models.AttachmentState;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class AttachmentPersistenceAdapter implements AttachmentStorePort {
    private static final RowMapper<Attachment> ATTACHMENT_MAPPER = (rs, row) ->
            new Attachment(rs.getObject("id", UUID.class), rs.getObject("ticket_id", UUID.class),
                    rs.getObject("uploader_id", UUID.class), rs.getString("file_name"),
                    rs.getString("content_type"), rs.getLong("declared_size"),
                    rs.getObject("actual_size", Long.class), rs.getString("object_key"),
                    AttachmentState.valueOf(rs.getString("state")), instant(rs, "created_at"),
                    instant(rs, "upload_expires_at"), instant(rs, "ready_at"));
    private final JdbcTemplate jdbc;

    public AttachmentPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<TicketAttachmentAccess> ticket(UUID ticketId, boolean lock) {
        String sql = "SELECT id, requester_id, assignee_id, status FROM ticket WHERE id = ?"
                + (lock ? " FOR UPDATE" : "");
        return jdbc.query(sql, (rs, row) -> new TicketAttachmentAccess(
                rs.getObject("id", UUID.class), rs.getObject("requester_id", UUID.class),
                rs.getObject("assignee_id", UUID.class), TicketStatus.valueOf(rs.getString("status"))),
                ticketId).stream().findFirst();
    }

    @Override
    public int reservedCount(UUID ticketId, Instant now) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM attachment WHERE ticket_id = ?
                AND (state = 'READY' OR state = 'PENDING' AND upload_expires_at > ?)
                """, Integer.class, ticketId, Timestamp.from(now));
    }

    @Override
    public void save(Attachment attachment) {
        jdbc.update("""
                INSERT INTO attachment (id, ticket_id, uploader_id, file_name, content_type,
                    declared_size, object_key, state, created_at, upload_expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, ?)
                """, attachment.id(), attachment.ticketId(), attachment.uploaderId(),
                attachment.fileName(), attachment.contentType(), attachment.declaredSize(),
                attachment.objectKey(), Timestamp.from(attachment.createdAt()),
                Timestamp.from(attachment.uploadExpiresAt()));
    }

    @Override
    public Optional<Attachment> find(UUID ticketId, UUID attachmentId) {
        return jdbc.query("SELECT * FROM attachment WHERE ticket_id = ? AND id = ?",
                ATTACHMENT_MAPPER, ticketId, attachmentId).stream().findFirst();
    }

    @Override
    public List<Attachment> findReady(UUID ticketId) {
        return jdbc.query("""
                SELECT * FROM attachment WHERE ticket_id = ? AND state = 'READY'
                ORDER BY created_at, id
                """, ATTACHMENT_MAPPER, ticketId);
    }

    @Override
    public boolean markReady(UUID attachmentId, long sizeBytes, Instant now) {
        return jdbc.update("""
                UPDATE attachment SET state = 'READY', actual_size = ?, ready_at = ?
                WHERE id = ? AND state = 'PENDING'
                """, sizeBytes, Timestamp.from(now), attachmentId) == 1;
    }

    @Override
    public void markRejected(UUID attachmentId) {
        jdbc.update("UPDATE attachment SET state = 'REJECTED' WHERE id = ? AND state = 'PENDING'",
                attachmentId);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
