package dev.gad.helpdesk.ticket.domain.models;

import dev.gad.helpdesk.ticket.domain.exception.InvalidAssignmentException;

import java.util.Objects;
import java.util.UUID;

public record TicketAssignment(UUID ticketId, TicketStatus status, UUID assigneeId, long version) {
    public TicketAssignment assign(UUID nextAssigneeId) {
        Objects.requireNonNull(nextAssigneeId, "nextAssigneeId");
        if (status != TicketStatus.NEW
                && status != TicketStatus.ASSIGNED
                && status != TicketStatus.IN_PROGRESS
                && status != TicketStatus.WAITING_FOR_USER) {
            throw new InvalidAssignmentException("El estado del ticket no permite asignación");
        }
        if (nextAssigneeId.equals(assigneeId)) {
            throw new InvalidAssignmentException("El técnico ya está asignado");
        }
        return new TicketAssignment(
                ticketId,
                status == TicketStatus.NEW ? TicketStatus.ASSIGNED : status,
                nextAssigneeId,
                version + 1);
    }
}
