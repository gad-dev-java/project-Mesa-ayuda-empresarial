package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import java.time.Instant;
import java.util.UUID;

public record HistoryItemResponse(
        UUID id,
        String action,
        UUID actorId,
        String oldValue,
        String newValue,
        String reason,
        Instant createdAt) {}
