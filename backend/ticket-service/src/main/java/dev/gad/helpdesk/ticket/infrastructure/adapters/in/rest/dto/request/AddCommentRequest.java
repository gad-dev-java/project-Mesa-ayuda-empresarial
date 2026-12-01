package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request;

import dev.gad.helpdesk.ticket.domain.models.CommentVisibility;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AddCommentRequest(
        @NotBlank @Size(max = 5000) String body,
        @NotNull CommentVisibility visibility) {}
