package dev.gad.helpdesk.ticket.domain.models;

import dev.gad.helpdesk.ticket.domain.exception.InvalidTicketTransitionException;

import java.time.Instant;
import java.util.UUID;

public record TicketLifecycle(
        UUID id, TicketStatus status, UUID requesterId, UUID assigneeId,
        Instant resolvedAt, long version) {

    public TicketLifecycle transition(TicketStatus next, Instant occurredAt) {
        if (next == null || !allowed(status, next)) {
            throw new InvalidTicketTransitionException();
        }
        Instant nextResolvedAt = switch (next) {
            case RESOLVED -> occurredAt;
            case IN_PROGRESS -> null;
            default -> resolvedAt;
        };
        return new TicketLifecycle(
                id, next, requesterId, assigneeId, nextResolvedAt, version + 1);
    }

    private static boolean allowed(TicketStatus from, TicketStatus to) {
        return switch (from) {
            case ASSIGNED -> to == TicketStatus.IN_PROGRESS;
            case IN_PROGRESS -> to == TicketStatus.WAITING_FOR_USER || to == TicketStatus.RESOLVED;
            case WAITING_FOR_USER -> to == TicketStatus.IN_PROGRESS;
            case RESOLVED -> to == TicketStatus.CLOSED || to == TicketStatus.IN_PROGRESS;
            case NEW, CLOSED -> false;
        };
    }
}
