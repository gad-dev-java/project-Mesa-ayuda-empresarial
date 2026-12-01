package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request;

import dev.gad.helpdesk.ticket.domain.models.Priority;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateTicketRequest(
        @NotBlank @Size(min = 5, max = 150) String title,
        @NotBlank @Size(min = 10, max = 10000) String description,
        @NotNull UUID categoryId,
        @NotNull Priority priority) {}
