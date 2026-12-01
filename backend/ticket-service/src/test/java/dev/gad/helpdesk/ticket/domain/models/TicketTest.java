package dev.gad.helpdesk.ticket.domain.models;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.gad.helpdesk.ticket.domain.exception.InvalidTicketException;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

class TicketTest {
    @Test
    void snapshotsDeadlinesUsingInjectedClock() {
        Instant now = Instant.parse("2026-12-01T12:00:00Z");
        Ticket ticket =
                Ticket.create(
                        new TicketContent("  Fallo de red  ", "  No puedo conectarme a la red  "),
                        Priority.HIGH,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        new SlaPolicy(Priority.HIGH, 60, 480),
                        Clock.fixed(now, ZoneOffset.UTC));

        assertEquals("Fallo de red", ticket.title());
        assertEquals(TicketStatus.NEW, ticket.status());
        assertEquals(now.plusSeconds(3600), ticket.responseDueAt());
        assertEquals(now.plusSeconds(28800), ticket.resolutionDueAt());
        assertEquals(60, ticket.responseSlaMinutes());
    }

    @Test
    void rejectsContentThatBecomesTooShortAfterTrimming() {
        assertThrows(
                InvalidTicketException.class,
                () -> new TicketContent("  ABC  ", "Descripción suficientemente larga"));
        assertThrows(
                InvalidTicketException.class,
                () -> new TicketContent("Título correcto", "  corta  "));
    }
}
