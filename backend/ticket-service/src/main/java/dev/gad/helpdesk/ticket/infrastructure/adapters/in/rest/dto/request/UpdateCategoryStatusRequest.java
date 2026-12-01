package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request;

import jakarta.validation.constraints.NotNull;

public record UpdateCategoryStatusRequest(@NotNull Boolean active) {}
