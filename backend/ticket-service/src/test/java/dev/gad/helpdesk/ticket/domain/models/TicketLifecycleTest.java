package dev.gad.helpdesk.ticket.domain.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.gad.helpdesk.ticket.domain.exception.InvalidTicketTransitionException;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

class TicketLifecycleTest {
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");
    private final UUID ticketId = UUID.randomUUID();
    private final UUID requester = UUID.randomUUID();
    private final UUID technician = UUID.randomUUID();

    @Test
    void permitsExactlyTheDocumentedTransitions() {
        Map<TicketStatus, Set<TicketStatus>> allowed = Map.of(
                TicketStatus.NEW, Set.of(),
                TicketStatus.ASSIGNED, Set.of(TicketStatus.IN_PROGRESS),
                TicketStatus.IN_PROGRESS,
                Set.of(TicketStatus.WAITING_FOR_USER, TicketStatus.RESOLVED),
                TicketStatus.WAITING_FOR_USER, Set.of(TicketStatus.IN_PROGRESS),
                TicketStatus.RESOLVED, Set.of(TicketStatus.CLOSED, TicketStatus.IN_PROGRESS),
                TicketStatus.CLOSED, Set.of());
        for (TicketStatus from : TicketStatus.values()) {
            for (TicketStatus to : TicketStatus.values()) {
                TicketLifecycle ticket = ticket(from);
                if (allowed.get(from).contains(to)) {
                    TicketLifecycle updated = ticket.transition(to, NOW);
                    assertEquals(to, updated.status());
                    assertEquals(4, updated.version());
                } else {
                    assertThrows(InvalidTicketTransitionException.class,
                            () -> ticket.transition(to, NOW));
                }
            }
        }
    }

    @Test
    void resolvingSetsTimeReopeningClearsItAndClosingPreservesIt() {
        TicketLifecycle resolved = ticket(TicketStatus.IN_PROGRESS)
                .transition(TicketStatus.RESOLVED, NOW);
        assertEquals(NOW, resolved.resolvedAt());
        assertEquals(NOW, resolved.transition(TicketStatus.CLOSED, NOW.plusSeconds(60)).resolvedAt());
        assertNull(resolved.transition(TicketStatus.IN_PROGRESS, NOW.plusSeconds(60)).resolvedAt());
    }

    private TicketLifecycle ticket(TicketStatus status) {
        return new TicketLifecycle(ticketId, status, requester, technician, null, 3);
    }
}
