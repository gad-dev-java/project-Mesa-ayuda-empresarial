package dev.gad.helpdesk.ticket.domain.models;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SlaBreachCandidateTest {
    private static final Instant DUE = Instant.parse("2026-12-01T12:00:00Z");

    @Test
    void marksLateCompletionsButNotCompletionsAtDeadline() {
        UUID id = UUID.randomUUID();
        var late = new SlaBreachCandidate(id, null, DUE, DUE.plusSeconds(60),
                DUE.plusSeconds(1), DUE.plusSeconds(61), false, false);
        assertEquals(List.of(SlaBreachKind.FIRST_RESPONSE, SlaBreachKind.RESOLUTION),
                late.dueKinds(DUE.plusSeconds(61)));

        var onTime = new SlaBreachCandidate(id, null, DUE, DUE.plusSeconds(60),
                DUE, DUE.plusSeconds(60), false, false);
        assertEquals(List.of(), onTime.dueKinds(DUE.plusSeconds(61)));
    }

    @Test
    void waitsForDeadlineAndSkipsPreviouslyRecordedKind() {
        var candidate = new SlaBreachCandidate(UUID.randomUUID(), null, DUE, DUE.plusSeconds(60),
                null, null, true, false);
        assertEquals(List.of(), candidate.dueKinds(DUE));
        assertEquals(List.of(SlaBreachKind.RESOLUTION), candidate.dueKinds(DUE.plusSeconds(60)));
    }
}
