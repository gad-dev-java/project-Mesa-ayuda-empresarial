package dev.gad.helpdesk.ticket.application.dto;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;

public record AttachmentView(UUID id, String fileName, String contentType,
        long sizeBytes, Instant createdAt, boolean thumbnailAvailable, URI thumbnailUrl) {}
