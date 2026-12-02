package dev.gad.helpdesk.ticket.domain.models;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record SlaBreachCandidate(
        UUID ticketId, UUID assigneeId, Instant responseDueAt, Instant resolutionDueAt,
        Instant firstRespondedAt, Instant resolvedAt,
        boolean responseBreached, boolean resolutionBreached) {

    public List<SlaBreachKind> dueKinds(Instant now) {
        List<SlaBreachKind> due = new ArrayList<>(2);
        if (!responseBreached && !now.isBefore(responseDueAt)
                && (firstRespondedAt == null || firstRespondedAt.isAfter(responseDueAt))) {
            due.add(SlaBreachKind.FIRST_RESPONSE);
        }
        if (!resolutionBreached && !now.isBefore(resolutionDueAt)
                && (resolvedAt == null || resolvedAt.isAfter(resolutionDueAt))) {
            due.add(SlaBreachKind.RESOLUTION);
        }
        return List.copyOf(due);
    }

    public Instant dueAt(SlaBreachKind kind) {
        return kind == SlaBreachKind.FIRST_RESPONSE ? responseDueAt : resolutionDueAt;
    }
}
