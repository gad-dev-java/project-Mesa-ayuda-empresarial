package dev.gad.helpdesk.ticket.domain.models;

import dev.gad.helpdesk.ticket.domain.exception.InvalidPriorityChangeException;

import java.util.Objects;
import java.util.UUID;

public record TicketPriorityChange(
        UUID ticketId, TicketStatus status, Priority priority, long version) {
    public TicketPriorityChange changeTo(Priority nextPriority) {
        Objects.requireNonNull(nextPriority, "nextPriority");
        if (status == TicketStatus.CLOSED) {
            throw new InvalidPriorityChangeException("Un ticket cerrado no permite cambiar prioridad");
        }
        if (priority == nextPriority) {
            return this;
        }
        return new TicketPriorityChange(ticketId, status, nextPriority, version + 1);
    }
}
