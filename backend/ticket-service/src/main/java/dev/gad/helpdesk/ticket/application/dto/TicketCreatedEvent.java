package dev.gad.helpdesk.ticket.application.dto;

import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.Ticket;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TicketCreatedEvent(
        UUID eventId,
        Instant occurredAt,
        UUID ticketId,
        UUID actorUserId,
        List<UUID> recipientUserIds,
        String title,
        Priority priority) {
    public static TicketCreatedEvent from(Ticket ticket) {
        return new TicketCreatedEvent(
                UUID.randomUUID(),
                ticket.createdAt(),
                ticket.id(),
                ticket.requesterId(),
                List.of(ticket.requesterId()),
                ticket.title(),
                ticket.priority());
    }
}
