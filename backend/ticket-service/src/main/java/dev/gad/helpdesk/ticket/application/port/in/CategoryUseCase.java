package dev.gad.helpdesk.ticket.application.port.in;

import dev.gad.helpdesk.ticket.application.dto.CreateCategoryCommand;
import dev.gad.helpdesk.ticket.application.dto.UpdateCategoryStatusCommand;
import dev.gad.helpdesk.ticket.domain.models.Category;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface CategoryUseCase {
    List<Category> list(boolean includeInactive, Set<String> roles);

    Category create(CreateCategoryCommand command, Set<String> roles);

    Category setActive(UUID id, UpdateCategoryStatusCommand command, Set<String> roles);
}
