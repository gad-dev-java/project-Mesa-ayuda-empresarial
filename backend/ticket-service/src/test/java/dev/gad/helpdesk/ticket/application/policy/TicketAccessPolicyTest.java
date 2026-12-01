package dev.gad.helpdesk.ticket.application.policy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Set;

class TicketAccessPolicyTest {
    private final TicketAccessPolicy policy = new TicketAccessPolicy();

    @Test
    void requesterCanReadOwnTicketButNotAnother() {
        assertTrue(policy.canRead("alice", Set.of("EMPLEADO"), "alice", "bob"));
        assertFalse(policy.canRead("alice", Set.of("EMPLEADO"), "other", "bob"));
    }

    @Test
    void technicianCanReadAssignedTicketAndAdminAnyTicket() {
        assertTrue(policy.canRead("bob", Set.of("TECNICO"), "alice", "bob"));
        assertFalse(policy.canRead("bob", Set.of("TECNICO"), "alice", "other"));
        assertTrue(policy.canRead("admin", Set.of("ADMIN"), "alice", "bob"));
    }

    @Test
    void noRoleCannotReadEvenWhenIdentifiersMatch() {
        assertFalse(policy.canRead("alice", Set.of(), "alice", "alice"));
    }
}
