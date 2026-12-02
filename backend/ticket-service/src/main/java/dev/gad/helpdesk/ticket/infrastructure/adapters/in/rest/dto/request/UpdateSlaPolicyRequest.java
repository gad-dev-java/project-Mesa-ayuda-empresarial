package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateSlaPolicyRequest(@NotNull @Min(1) Integer responseMinutes,
        @NotNull @Min(1) Integer resolutionMinutes) {}
