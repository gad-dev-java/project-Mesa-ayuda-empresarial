package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record PresignAttachmentResponse(UUID attachmentId, URI uploadUrl,
        Map<String, String> uploadHeaders, Instant expiresAt) {}
