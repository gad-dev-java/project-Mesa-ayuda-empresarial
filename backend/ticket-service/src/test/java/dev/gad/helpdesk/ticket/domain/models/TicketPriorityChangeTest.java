package dev.gad.helpdesk.ticket.domain.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.gad.helpdesk.ticket.domain.exception.InvalidPriorityChangeException;

import org.junit.jupiter.api.Test;

import java.util.UUID;

class TicketPriorityChangeTest {
    @Test
    void changeIncrementsVersionWhileSamePriorityDoesNotChangeState() {
        var before = new TicketPriorityChange(UUID.randomUUID(), TicketStatus.IN_PROGRESS,
                Priority.MEDIUM, 3);
        assertSame(before, before.changeTo(Priority.MEDIUM));
        var after = before.changeTo(Priority.HIGH);
        assertEquals(Priority.HIGH, after.priority());
        assertEquals(4, after.version());
        assertEquals(Priority.MEDIUM, before.priority());
    }

    @Test
    void closedTicketRejectsEvenSamePriority() {
        var closed = new TicketPriorityChange(UUID.randomUUID(), TicketStatus.CLOSED,
                Priority.MEDIUM, 3);
        assertThrows(InvalidPriorityChangeException.class, () -> closed.changeTo(Priority.MEDIUM));
    }
}
