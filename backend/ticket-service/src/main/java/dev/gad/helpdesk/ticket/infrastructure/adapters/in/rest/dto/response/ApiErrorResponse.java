package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import java.time.Instant;

public record ApiErrorResponse(String code, String message, Instant timestamp) {}
