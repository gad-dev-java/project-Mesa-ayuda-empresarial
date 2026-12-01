package dev.gad.helpdesk.ticket.application.service;

import dev.gad.helpdesk.ticket.application.dto.CreateCategoryCommand;
import dev.gad.helpdesk.ticket.application.dto.UpdateCategoryStatusCommand;
import dev.gad.helpdesk.ticket.application.exception.CategoryFailure;
import dev.gad.helpdesk.ticket.application.port.in.CategoryUseCase;
import dev.gad.helpdesk.ticket.application.port.out.CategoryStorePort;
import dev.gad.helpdesk.ticket.domain.models.Category;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class CategoryService implements CategoryUseCase {
    private final CategoryStorePort store;

    public CategoryService(CategoryStorePort store) {
        this.store = store;
    }

    @Transactional(readOnly = true)
    @Override
    public List<Category> list(boolean includeInactive, Set<String> roles) {
        if (includeInactive) {
            requireAdmin(roles);
            return store.findAll();
        }
        return store.findActive();
    }

    @Transactional
    @Override
    public Category create(CreateCategoryCommand command, Set<String> roles) {
        requireAdmin(roles);
        Category category = Category.create(command.name());
        if (store.existsByNameIgnoreCase(category.name())) {
            throw CategoryFailure.duplicateName();
        }
        return store.save(category);
    }

    @Transactional
    @Override
    public Category setActive(UUID id, UpdateCategoryStatusCommand command, Set<String> roles) {
        requireAdmin(roles);
        Category category = store.findById(id).orElseThrow(CategoryFailure::notFound);
        if (category.active() == command.active()) {
            return category;
        }
        return store.save(new Category(category.id(), category.name(), command.active()));
    }

    private static void requireAdmin(Set<String> roles) {
        if (!roles.contains("ADMIN")) {
            throw CategoryFailure.forbidden();
        }
    }
}
