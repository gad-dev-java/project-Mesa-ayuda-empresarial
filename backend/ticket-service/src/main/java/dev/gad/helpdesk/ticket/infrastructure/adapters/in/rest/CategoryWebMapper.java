package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.dto.CreateCategoryCommand;
import dev.gad.helpdesk.ticket.application.dto.UpdateCategoryStatusCommand;
import dev.gad.helpdesk.ticket.domain.models.Category;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.CreateCategoryRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.UpdateCategoryStatusRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.CategoryResponse;

import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface CategoryWebMapper {
    CreateCategoryCommand toCommand(CreateCategoryRequest request);

    UpdateCategoryStatusCommand toCommand(UpdateCategoryStatusRequest request);

    CategoryResponse toResponse(Category category);
}
