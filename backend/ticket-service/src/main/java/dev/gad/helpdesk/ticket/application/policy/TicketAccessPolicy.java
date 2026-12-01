package dev.gad.helpdesk.ticket.application.policy;

import java.util.Set;

/** Shared authorization rule for ticket use cases introduced in later stories. */
public final class TicketAccessPolicy {
    public boolean canRead(
            String actorId, Set<String> roles, String requesterId, String assigneeId) {
        return roles.contains("ADMIN")
                || roles.contains("EMPLEADO") && actorId.equals(requesterId)
                || roles.contains("TECNICO") && actorId.equals(assigneeId);
    }
}
