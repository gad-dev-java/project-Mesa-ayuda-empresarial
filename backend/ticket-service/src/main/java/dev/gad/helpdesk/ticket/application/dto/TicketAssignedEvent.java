package dev.gad.helpdesk.ticket.application.dto;

import java.time.Instant;
import java.util.UUID;

public record TicketAssignedEvent(
        UUID eventId,
        UUID ticketId,
        UUID actorUserId,
        UUID assigneeId,
        UUID previousAssigneeId,
        Instant occurredAt) {
    public static TicketAssignedEvent from(
            UUID ticketId, UUID actorUserId, UUID assigneeId,
            UUID previousAssigneeId, Instant occurredAt) {
        return new TicketAssignedEvent(
                UUID.randomUUID(), ticketId, actorUserId, assigneeId,
                previousAssigneeId, occurredAt);
    }
}
