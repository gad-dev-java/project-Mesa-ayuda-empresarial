package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;

import java.time.Instant;
import java.util.UUID;

public record TicketSummaryResponse(
        UUID id,
        String title,
        TicketStatus status,
        Priority priority,
        UUID categoryId,
        UUID requesterId,
        UUID assigneeId,
        Instant createdAt,
        Instant responseDueAt,
        Instant resolutionDueAt,
        Instant firstRespondedAt,
        Instant resolvedAt,
        boolean responseBreached,
        boolean resolutionBreached,
        long version) {}
