package dev.gad.helpdesk.ticket.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.ticket.application.exception.CategoryFailure;
import dev.gad.helpdesk.ticket.application.port.out.CategoryStorePort;
import dev.gad.helpdesk.ticket.domain.models.Category;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class CategoryPersistenceAdapter implements CategoryStorePort {
    private final SpringDataCategoryRepository repository;
    private final CategoryJpaMapper mapper;

    public CategoryPersistenceAdapter(
            SpringDataCategoryRepository repository, CategoryJpaMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    public List<Category> findActive() {
        return repository.findByActiveTrueOrderByNameAsc().stream().map(mapper::toDomain).toList();
    }

    @Override
    public List<Category> findAll() {
        return repository.findAllByOrderByNameAsc().stream().map(mapper::toDomain).toList();
    }

    @Override
    public Optional<Category> findById(UUID id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public boolean existsByNameIgnoreCase(String name) {
        return repository.existsByNameIgnoreCase(name);
    }

    @Override
    public Category save(Category category) {
        try {
            return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(category)));
        } catch (DataIntegrityViolationException error) {
            throw CategoryFailure.duplicateName();
        }
    }
}
