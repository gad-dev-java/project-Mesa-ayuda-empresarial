package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.application.dto.PendingOutboxEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface OutboxStorePort {
    List<PendingOutboxEvent> findPending(int limit);

    void markPublished(UUID eventId, Instant publishedAt);
}
