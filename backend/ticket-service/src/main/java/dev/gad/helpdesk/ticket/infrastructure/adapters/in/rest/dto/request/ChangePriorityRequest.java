package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request;

import dev.gad.helpdesk.ticket.domain.models.Priority;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ChangePriorityRequest(
        @NotNull Priority priority,
        @NotBlank @Size(max = 500) String reason,
        @NotNull @Min(0) Long expectedVersion) {}
