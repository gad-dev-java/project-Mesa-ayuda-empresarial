package dev.gad.helpdesk.ticket.domain.models;

import java.time.Instant;
import java.util.UUID;

public record Attachment(UUID id, UUID ticketId, UUID uploaderId, String fileName,
        String contentType, long declaredSize, Long actualSize, String objectKey,
        AttachmentState state, Instant createdAt, Instant uploadExpiresAt, Instant readyAt) {
    public boolean isReady() {
        return state == AttachmentState.READY;
    }

    public boolean isImage() {
        return "image/png".equals(contentType) || "image/jpeg".equals(contentType);
    }
}
