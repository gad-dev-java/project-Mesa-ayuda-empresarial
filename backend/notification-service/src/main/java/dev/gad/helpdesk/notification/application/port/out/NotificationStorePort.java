package dev.gad.helpdesk.notification.application.port.out;

import dev.gad.helpdesk.notification.application.dto.NotificationPage;
import dev.gad.helpdesk.notification.domain.models.Notification;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface NotificationStorePort {
    boolean saveIfNew(UUID eventId, Instant processedAt, List<Notification> notifications);

    NotificationPage findPage(UUID userId, boolean unreadOnly, int page, int size);

    boolean markRead(UUID userId, UUID notificationId, Instant readAt);
}
