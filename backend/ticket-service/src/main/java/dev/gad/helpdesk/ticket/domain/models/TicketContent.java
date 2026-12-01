package dev.gad.helpdesk.ticket.domain.models;

import dev.gad.helpdesk.ticket.domain.exception.InvalidTicketException;

public record TicketContent(String title, String description) {
    public TicketContent {
        if (title == null || description == null) {
            throw new InvalidTicketException("Título y descripción son obligatorios");
        }
        title = title.strip();
        description = description.strip();
        if (title.length() < 5 || title.length() > 150) {
            throw new InvalidTicketException("El título debe tener entre 5 y 150 caracteres");
        }
        if (description.length() < 10 || description.length() > 10000) {
            throw new InvalidTicketException(
                    "La descripción debe tener entre 10 y 10000 caracteres");
        }
    }
}
