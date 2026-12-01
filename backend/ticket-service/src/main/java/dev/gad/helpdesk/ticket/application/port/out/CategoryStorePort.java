package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.domain.models.Category;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoryStorePort {
    List<Category> findActive();

    List<Category> findAll();

    Optional<Category> findById(UUID id);

    boolean existsByNameIgnoreCase(String name);

    Category save(Category category);
}
