package dev.gad.helpdesk.notification.application.port.in;

import dev.gad.helpdesk.notification.application.dto.NotificationPage;
import java.util.UUID;

public interface NotificationInboxUseCase {
    NotificationPage list(UUID userId, boolean unreadOnly, int page, int size);

    void markRead(UUID userId, UUID notificationId);
}
