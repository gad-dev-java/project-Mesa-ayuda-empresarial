package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.port.in.ListTechniciansUseCase;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.TechnicianResponse;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/technicians")
public class TechnicianController {
    private final ListTechniciansUseCase service;
    private final TicketWebMapper mapper;

    public TechnicianController(ListTechniciansUseCase service, TicketWebMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @GetMapping
    public List<TechnicianResponse> list(Authentication authentication) {
        return service.technicians(JwtPrincipal.roles(authentication)).stream()
                .map(mapper::toResponse)
                .toList();
    }
}
