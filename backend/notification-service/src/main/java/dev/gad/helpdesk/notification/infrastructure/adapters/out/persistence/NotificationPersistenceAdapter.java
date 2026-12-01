package dev.gad.helpdesk.notification.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.notification.application.dto.NotificationPage;
import dev.gad.helpdesk.notification.application.port.out.NotificationStorePort;
import dev.gad.helpdesk.notification.domain.models.Notification;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class NotificationPersistenceAdapter implements NotificationStorePort {
    private final JdbcTemplate jdbc;

    public NotificationPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean saveIfNew(UUID eventId, Instant processedAt, List<Notification> notifications) {
        int inserted = jdbc.update("""
                INSERT INTO processed_event (event_id, processed_at) VALUES (?, ?)
                ON CONFLICT (event_id) DO NOTHING
                """, eventId, Timestamp.from(processedAt));
        if (inserted == 0) return false;
        for (Notification notification : notifications) {
            jdbc.update("""
                    INSERT INTO notification
                        (id, event_id, recipient_id, ticket_id, type, text, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (event_id, recipient_id) DO NOTHING
                    """, notification.id(), eventId, notification.recipientId(), notification.ticketId(),
                    notification.type(), notification.text(), Timestamp.from(notification.createdAt()));
        }
        return true;
    }

    @Override
    public NotificationPage findPage(UUID userId, boolean unreadOnly, int page, int size) {
        String where = " WHERE recipient_id = ?" + (unreadOnly ? " AND read_at IS NULL" : "");
        long total = jdbc.queryForObject("SELECT count(*) FROM notification" + where, Long.class, userId);
        List<Notification> items = jdbc.query("""
                SELECT id, recipient_id, ticket_id, type, text, created_at, read_at
                FROM notification
                """ + where + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, row) -> {
                    Timestamp readAt = rs.getTimestamp("read_at");
                    return new Notification(rs.getObject("id", UUID.class),
                            rs.getObject("recipient_id", UUID.class), rs.getObject("ticket_id", UUID.class),
                            rs.getString("type"), rs.getString("text"),
                            rs.getTimestamp("created_at").toInstant(),
                            readAt == null ? null : readAt.toInstant());
                }, userId, size, (long) page * size);
        return new NotificationPage(items, page, size, total);
    }

    @Override
    public boolean markRead(UUID userId, UUID notificationId, Instant readAt) {
        return jdbc.update("""
                UPDATE notification SET read_at = COALESCE(read_at, ?)
                WHERE id = ? AND recipient_id = ?
                """, Timestamp.from(readAt), notificationId, userId) == 1;
    }
}
