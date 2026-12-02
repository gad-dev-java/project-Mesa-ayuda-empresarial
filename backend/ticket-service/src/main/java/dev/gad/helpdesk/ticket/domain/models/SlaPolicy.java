package dev.gad.helpdesk.ticket.domain.models;

import dev.gad.helpdesk.ticket.domain.exception.InvalidSlaPolicyException;

public record SlaPolicy(Priority priority, int responseMinutes, int resolutionMinutes) {
    public SlaPolicy {
        if (priority == null) {
            throw new InvalidSlaPolicyException("Prioridad requerida");
        }
        if (responseMinutes <= 0 || resolutionMinutes < responseMinutes) {
            throw new InvalidSlaPolicyException(
                    "Los plazos SLA deben ser positivos y la resolución no puede ser menor que la respuesta");
        }
    }
}
