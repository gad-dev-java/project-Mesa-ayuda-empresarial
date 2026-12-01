package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import dev.gad.helpdesk.ticket.domain.models.CommentVisibility;
import java.time.Instant;
import java.util.UUID;

public record CommentResponse(UUID id, UUID authorId, String body, CommentVisibility visibility, Instant createdAt) {}
