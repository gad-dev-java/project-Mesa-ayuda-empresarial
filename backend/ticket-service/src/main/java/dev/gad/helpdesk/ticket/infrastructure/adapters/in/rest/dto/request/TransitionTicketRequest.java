package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request;

import dev.gad.helpdesk.ticket.domain.models.TicketStatus;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TransitionTicketRequest(
        @NotNull TicketStatus newStatus,
        @Size(max = 500) String reason,
        @NotNull @Min(0) Long expectedVersion) {}
