package dev.gad.helpdesk.ticket.domain.models;

import java.util.Objects;

public record SlaPolicy(Priority priority, int responseMinutes, int resolutionMinutes) {
    public SlaPolicy {
        Objects.requireNonNull(priority, "priority");
        if (responseMinutes <= 0 || resolutionMinutes < responseMinutes) {
            throw new IllegalArgumentException("Política SLA inválida");
        }
    }
}
