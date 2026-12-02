package dev.gad.helpdesk.ticket.domain.models;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

public record TicketHistory(
        UUID id,
        UUID ticketId,
        UUID actorId,
        String action,
        String oldValue,
        String newValue,
        String reason,
        Instant createdAt) {
    public static final UUID SYSTEM_ACTOR_ID = new UUID(0, 0);

    public static TicketHistory slaBreached(UUID ticketId, SlaBreachKind kind, Instant occurredAt) {
        return new TicketHistory(UUID.randomUUID(), ticketId, SYSTEM_ACTOR_ID,
                "SLA_BREACHED", null, kind.name(), null, occurredAt);
    }

    public static TicketHistory created(Ticket ticket) {
        return new TicketHistory(
                UUID.randomUUID(),
                ticket.id(),
                ticket.requesterId(),
                "CREATED",
                null,
                ticket.status().name(),
                null,
                ticket.createdAt());
    }

    public static TicketHistory assigned(
            UUID ticketId, UUID actorId, UUID previousAssigneeId, UUID assigneeId, Clock clock) {
        return new TicketHistory(
                UUID.randomUUID(), ticketId, actorId,
                previousAssigneeId == null ? "ASSIGNED" : "REASSIGNED",
                previousAssigneeId == null ? null : previousAssigneeId.toString(),
                assigneeId.toString(), null, clock.instant());
    }

    public static TicketHistory statusChanged(
            UUID ticketId, UUID actorId, TicketStatus from, TicketStatus to,
            String reason, Instant occurredAt) {
        return new TicketHistory(
                UUID.randomUUID(), ticketId, actorId, "STATUS_CHANGED",
                from.name(), to.name(), reason, occurredAt);
    }

    public static TicketHistory priorityChanged(
            UUID ticketId, UUID actorId, Priority from, Priority to,
            String reason, Instant occurredAt) {
        return new TicketHistory(
                UUID.randomUUID(), ticketId, actorId, "PRIORITY_CHANGED",
                from.name(), to.name(), reason, occurredAt);
    }

    public static TicketHistory commentAdded(TicketComment comment, boolean firstResponse) {
        String action = comment.visibility() == CommentVisibility.INTERNAL
                ? "INTERNAL_NOTE_ADDED"
                : firstResponse ? "FIRST_RESPONSE" : "PUBLIC_COMMENT_ADDED";
        return new TicketHistory(
                UUID.randomUUID(), comment.ticketId(), comment.authorId(), action,
                null, comment.id().toString(), null, comment.createdAt());
    }
}
