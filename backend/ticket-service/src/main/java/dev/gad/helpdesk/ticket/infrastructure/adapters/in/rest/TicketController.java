package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.service.TicketService;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.CreateTicketRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.TicketDetailResponse;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/tickets")
public class TicketController {
    private final TicketService service;
    private final TicketWebMapper mapper;

    public TicketController(TicketService service, TicketWebMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketDetailResponse create(
            @Valid @RequestBody CreateTicketRequest request,
            @RequestHeader("Idempotency-Key") String key,
            Authentication authentication) {
        UUID requesterId;
        try {
            requesterId =
                    UUID.fromString(
                            ((JwtAuthenticationToken) authentication).getToken().getSubject());
        } catch (IllegalArgumentException | ClassCastException error) {
            throw TicketFailure.invalidRequester();
        }
        Set<String> roles =
                authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .filter(Objects::nonNull)
                        .filter(authority -> authority.startsWith("ROLE_"))
                        .map(authority -> authority.substring(5))
                        .collect(Collectors.toUnmodifiableSet());
        return mapper.toResponse(
                service.create(mapper.toCommand(request), key, requesterId, roles));
    }
}
