package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PresignAttachmentRequest(@NotBlank String fileName,
        @NotBlank String contentType, @NotNull Long sizeBytes) {}
