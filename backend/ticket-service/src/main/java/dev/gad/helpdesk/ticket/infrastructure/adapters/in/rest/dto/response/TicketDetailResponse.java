package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TicketDetailResponse(
        UUID id,
        String title,
        String description,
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
        long version,
        List<CommentResponse> comments,
        List<AttachmentResponse> attachments,
        List<HistoryItemResponse> history) {}
