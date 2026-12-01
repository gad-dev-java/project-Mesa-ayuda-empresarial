package dev.gad.helpdesk.ticket.application.dto;

import dev.gad.helpdesk.ticket.domain.models.CommentVisibility;
import java.util.UUID;

public record AddCommentCommand(UUID ticketId, String body, CommentVisibility visibility) {}
