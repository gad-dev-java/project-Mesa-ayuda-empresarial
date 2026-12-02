package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import dev.gad.helpdesk.ticket.domain.models.AttachmentState;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;

public record AttachmentResponse(UUID id, String fileName, String contentType,
        long sizeBytes, AttachmentState state, boolean thumbnailAvailable,
        URI thumbnailUrl, Instant createdAt) {}
