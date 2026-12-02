package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.application.dto.TicketAttachmentAccess;
import dev.gad.helpdesk.ticket.domain.models.Attachment;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AttachmentStorePort {
    Optional<TicketAttachmentAccess> ticket(UUID ticketId, boolean lock);

    int reservedCount(UUID ticketId, Instant now);

    void save(Attachment attachment);

    Optional<Attachment> find(UUID ticketId, UUID attachmentId);

    List<Attachment> findReady(UUID ticketId);

    boolean markReady(UUID attachmentId, long sizeBytes, Instant now);

    void markRejected(UUID attachmentId);
}
