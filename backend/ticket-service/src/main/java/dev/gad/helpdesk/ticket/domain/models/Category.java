package dev.gad.helpdesk.ticket.domain.models;

import dev.gad.helpdesk.ticket.domain.exception.InvalidCategoryNameException;

import java.util.Objects;
import java.util.UUID;

public record Category(UUID id, String name, boolean active) {
    public Category {
        Objects.requireNonNull(id, "id");
        if (name == null) {
            throw new InvalidCategoryNameException();
        }
        name = name.strip();
        if (name.length() < 2 || name.length() > 80) {
            throw new InvalidCategoryNameException();
        }
    }

    public static Category create(String name) {
        return new Category(UUID.randomUUID(), name, true);
    }
}
