package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AssignTicketRequest(
        @NotNull UUID assigneeId, @NotNull @Min(0) Long expectedVersion) {}
