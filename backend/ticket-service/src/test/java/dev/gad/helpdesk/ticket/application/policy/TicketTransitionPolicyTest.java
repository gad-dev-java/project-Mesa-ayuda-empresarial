package dev.gad.helpdesk.ticket.application.policy;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.domain.models.TicketLifecycle;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

class TicketTransitionPolicyTest {
    private final UUID requester = UUID.randomUUID();
    private final UUID assigned = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();
    private final TicketTransitionPolicy policy = new TicketTransitionPolicy();

    @Test
    void technicianMustBeAssignedWhileAdminMayActForTechnician() {
        var ticket = ticket(TicketStatus.ASSIGNED);
        assertDoesNotThrow(() -> policy.requireAllowed(
                ticket, TicketStatus.IN_PROGRESS, assigned, Set.of("TECNICO")));
        assertDoesNotThrow(() -> policy.requireAllowed(
                ticket, TicketStatus.IN_PROGRESS, other, Set.of("ADMIN")));
        assertThrows(TicketFailure.class, () -> policy.requireAllowed(
                ticket, TicketStatus.IN_PROGRESS, other, Set.of("TECNICO")));
        assertThrows(TicketFailure.class, () -> policy.requireAllowed(
                ticket, TicketStatus.IN_PROGRESS, requester, Set.of("EMPLEADO")));
    }

    @Test
    void requesterMayReopenOrCloseButAdminMayOnlyClose() {
        var ticket = ticket(TicketStatus.RESOLVED);
        assertDoesNotThrow(() -> policy.requireAllowed(
                ticket, TicketStatus.IN_PROGRESS, requester, Set.of("EMPLEADO")));
        assertDoesNotThrow(() -> policy.requireAllowed(
                ticket, TicketStatus.CLOSED, requester, Set.of("EMPLEADO")));
        assertDoesNotThrow(() -> policy.requireAllowed(
                ticket, TicketStatus.CLOSED, other, Set.of("ADMIN")));
        assertThrows(TicketFailure.class, () -> policy.requireAllowed(
                ticket, TicketStatus.IN_PROGRESS, other, Set.of("ADMIN")));
        assertThrows(TicketFailure.class, () -> policy.requireAllowed(
                ticket, TicketStatus.CLOSED, assigned, Set.of("TECNICO")));
    }

    private TicketLifecycle ticket(TicketStatus status) {
        return new TicketLifecycle(UUID.randomUUID(), status, requester, assigned, null, 0);
    }
}
