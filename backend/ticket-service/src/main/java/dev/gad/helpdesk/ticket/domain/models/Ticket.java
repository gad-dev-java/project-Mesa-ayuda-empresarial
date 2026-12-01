package dev.gad.helpdesk.ticket.domain.models;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

public record Ticket(
        UUID id,
        String title,
        String description,
        TicketStatus status,
        Priority priority,
        UUID categoryId,
        UUID requesterId,
        Instant createdAt,
        int responseSlaMinutes,
        int resolutionSlaMinutes,
        Instant responseDueAt,
        Instant resolutionDueAt) {
    public static Ticket create(
            TicketContent content,
            Priority priority,
            UUID categoryId,
            UUID requesterId,
            SlaPolicy policy,
            Clock clock) {
        Objects.requireNonNull(content, "content");
        Objects.requireNonNull(priority, "priority");
        Objects.requireNonNull(categoryId, "categoryId");
        Objects.requireNonNull(requesterId, "requesterId");
        Objects.requireNonNull(policy, "policy");
        if (policy.priority() != priority) {
            throw new IllegalArgumentException("La política SLA no corresponde a la prioridad");
        }
        Instant now = clock.instant();
        return new Ticket(
                UUID.randomUUID(),
                content.title(),
                content.description(),
                TicketStatus.NEW,
                priority,
                categoryId,
                requesterId,
                now,
                policy.responseMinutes(),
                policy.resolutionMinutes(),
                now.plus(policy.responseMinutes(), ChronoUnit.MINUTES),
                now.plus(policy.resolutionMinutes(), ChronoUnit.MINUTES));
    }
}
