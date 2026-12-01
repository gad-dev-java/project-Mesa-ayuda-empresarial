package dev.gad.helpdesk.ticket.domain.models;

import dev.gad.helpdesk.ticket.domain.exception.InvalidTicketCommentException;
import java.time.Instant;
import java.util.UUID;

public record TicketComment(
        UUID id, UUID ticketId, UUID authorId, String body,
        CommentVisibility visibility, Instant createdAt) {
    public TicketComment {
        if (id == null || ticketId == null || authorId == null || visibility == null || createdAt == null
                || body == null || body.isBlank() || body.length() > 5000) {
            throw new InvalidTicketCommentException();
        }
    }
}
