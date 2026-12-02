package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.port.in.ManageSlaPoliciesUseCase;
import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.UpdateSlaPolicyRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.SlaPolicyResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sla-policies")
public class SlaPolicyController {
    private final ManageSlaPoliciesUseCase policies;
    private final SlaPolicyWebMapper mapper;

    public SlaPolicyController(ManageSlaPoliciesUseCase policies, SlaPolicyWebMapper mapper) {
        this.policies = policies;
        this.mapper = mapper;
    }

    @GetMapping
    public List<SlaPolicyResponse> list(Authentication authentication) {
        return policies.list(JwtPrincipal.roles(authentication)).stream()
                .map(mapper::toResponse).toList();
    }

    @PutMapping("/{priority}")
    public SlaPolicyResponse update(@PathVariable Priority priority,
            @Valid @RequestBody UpdateSlaPolicyRequest request, Authentication authentication) {
        return mapper.toResponse(policies.update(priority, mapper.toCommand(request),
                JwtPrincipal.roles(authentication)));
    }
}
