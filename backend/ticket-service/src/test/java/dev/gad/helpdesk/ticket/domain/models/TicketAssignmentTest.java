package dev.gad.helpdesk.ticket.domain.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.gad.helpdesk.ticket.domain.exception.InvalidAssignmentException;

import org.junit.jupiter.api.Test;

import java.util.UUID;

class TicketAssignmentTest {
    private final UUID ticketId = UUID.randomUUID();
    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();

    @Test
    void firstAssignmentMovesNewTicketToAssigned() {
        var updated = new TicketAssignment(ticketId, TicketStatus.NEW, null, 0).assign(first);
        assertEquals(TicketStatus.ASSIGNED, updated.status());
        assertEquals(first, updated.assigneeId());
        assertEquals(1, updated.version());
    }

    @Test
    void reassignmentPreservesActiveStatusAndIncrementsVersion() {
        for (var status : new TicketStatus[] {
                TicketStatus.ASSIGNED, TicketStatus.IN_PROGRESS, TicketStatus.WAITING_FOR_USER
        }) {
            var updated = new TicketAssignment(ticketId, status, first, 3).assign(second);
            assertEquals(status, updated.status());
            assertEquals(second, updated.assigneeId());
            assertEquals(4, updated.version());
        }
    }

    @Test
    void rejectsCompletedOrDuplicateAssignment() {
        for (var status : new TicketStatus[] {TicketStatus.RESOLVED, TicketStatus.CLOSED}) {
            assertThrows(InvalidAssignmentException.class,
                    () -> new TicketAssignment(ticketId, status, first, 3).assign(second));
        }
        assertThrows(InvalidAssignmentException.class,
                () -> new TicketAssignment(ticketId, TicketStatus.ASSIGNED, first, 3).assign(first));
    }
}
