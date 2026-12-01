package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.port.in.CategoryUseCase;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.CreateCategoryRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.UpdateCategoryStatusRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.CategoryResponse;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {
    private final CategoryUseCase service;
    private final CategoryWebMapper mapper;

    public CategoryController(CategoryUseCase service, CategoryWebMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @GetMapping
    public List<CategoryResponse> list(
            @RequestParam(defaultValue = "false") boolean includeInactive,
            Authentication authentication) {
        return service.list(includeInactive, roles(authentication)).stream()
                .map(mapper::toResponse)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponse create(
            @Valid @RequestBody CreateCategoryRequest input, Authentication authentication) {
        return mapper.toResponse(service.create(mapper.toCommand(input), roles(authentication)));
    }

    @PatchMapping("/{categoryId}")
    public CategoryResponse setActive(
            @PathVariable UUID categoryId,
            @Valid @RequestBody UpdateCategoryStatusRequest input,
            Authentication authentication) {
        return mapper.toResponse(
                service.setActive(categoryId, mapper.toCommand(input), roles(authentication)));
    }

    private static Set<String> roles(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(Objects::nonNull)
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring(5))
                .collect(Collectors.toUnmodifiableSet());
    }
}
