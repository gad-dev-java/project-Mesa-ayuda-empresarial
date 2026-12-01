package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.dto.TicketQuery;
import dev.gad.helpdesk.ticket.application.service.TicketQueryService;
import dev.gad.helpdesk.ticket.application.service.TicketService;
import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.CreateTicketRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.TicketDetailResponse;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.TicketPageResponse;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
    private final TicketQueryService queries;
    private final TicketWebMapper mapper;

    public TicketController(TicketService service, TicketQueryService queries, TicketWebMapper mapper) {
        this.service = service;
        this.queries = queries;
        this.mapper = mapper;
    }

    @GetMapping
    public TicketPageResponse list(
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) Priority priority,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        return mapper.toPage(queries.list(
                new TicketQuery(status, priority, categoryId, q, page, size),
                requesterId(authentication), roles(authentication)));
    }

    @GetMapping("/{ticketId}")
    public TicketDetailResponse get(@PathVariable UUID ticketId, Authentication authentication) {
        return mapper.toResponse(
                queries.get(ticketId, requesterId(authentication), roles(authentication)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketDetailResponse create(
            @Valid @RequestBody CreateTicketRequest request,
            @RequestHeader("Idempotency-Key") String key,
            Authentication authentication) {
        return mapper.toResponse(
                service.create(
                        mapper.toCommand(request), key,
                        requesterId(authentication), roles(authentication)));
    }

    private static UUID requesterId(Authentication authentication) {
        try {
            return UUID.fromString(
                    Objects.requireNonNull(((JwtAuthenticationToken) authentication).getToken().getSubject()));
        } catch (IllegalArgumentException | ClassCastException error) {
            throw TicketFailure.invalidRequester();
        }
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
