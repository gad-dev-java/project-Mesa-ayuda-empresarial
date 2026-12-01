package dev.gad.helpdesk.ticket.application.policy;

import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.domain.models.TicketLifecycle;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;

import java.util.Set;
import java.util.UUID;

public final class TicketTransitionPolicy {
    public void requireAllowed(
            TicketLifecycle ticket, TicketStatus next, UUID actorId, Set<String> roles) {
        boolean requester = roles.contains("EMPLEADO")
                && actorId.equals(ticket.requesterId());
        boolean administrator = roles.contains("ADMIN");
        boolean assignedTechnician = roles.contains("TECNICO")
                && actorId.equals(ticket.assigneeId());

        if (ticket.status() == TicketStatus.RESOLVED) {
            if (next == TicketStatus.IN_PROGRESS && requester
                    || next == TicketStatus.CLOSED && (requester || administrator)) {
                return;
            }
        } else if (administrator || assignedTechnician) {
            return;
        }
        throw TicketFailure.forbidden();
    }
}
