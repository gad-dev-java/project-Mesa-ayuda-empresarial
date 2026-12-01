package dev.gad.helpdesk.ticket.application.dto;

import dev.gad.helpdesk.ticket.domain.models.TicketLifecycle;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

public record TicketStatusChangedEvent(
        UUID eventId, UUID ticketId, UUID actorUserId, List<UUID> recipientUserIds,
        TicketStatus from, TicketStatus to, Instant occurredAt) {

    public static TicketStatusChangedEvent from(
            TicketLifecycle before, TicketLifecycle after, UUID actorUserId, Instant occurredAt) {
        LinkedHashSet<UUID> recipients = new LinkedHashSet<>();
        recipients.add(before.requesterId());
        if (before.assigneeId() != null) {
            recipients.add(before.assigneeId());
        }
        recipients.remove(actorUserId);
        return new TicketStatusChangedEvent(
                UUID.randomUUID(), before.id(), actorUserId,
                List.copyOf(recipients), before.status(), after.status(), occurredAt);
    }
}
