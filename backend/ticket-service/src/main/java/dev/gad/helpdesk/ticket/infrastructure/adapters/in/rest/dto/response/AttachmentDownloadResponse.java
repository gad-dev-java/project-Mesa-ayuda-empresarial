package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import java.net.URI;
import java.time.Instant;

public record AttachmentDownloadResponse(URI downloadUrl, Instant expiresAt) {}
