package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.dto.TicketQuery;
import dev.gad.helpdesk.ticket.application.port.in.AddTicketCommentUseCase;
import dev.gad.helpdesk.ticket.application.port.in.AssignTicketUseCase;
import dev.gad.helpdesk.ticket.application.port.in.ChangeTicketPriorityUseCase;
import dev.gad.helpdesk.ticket.application.port.in.CreateTicketUseCase;
import dev.gad.helpdesk.ticket.application.port.in.QueryTicketsUseCase;
import dev.gad.helpdesk.ticket.application.port.in.ManageAttachmentsUseCase;
import dev.gad.helpdesk.ticket.application.port.in.TransitionTicketUseCase;
import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.CreateTicketRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.AssignTicketRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.ChangePriorityRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.TransitionTicketRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.AddCommentRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.CommentResponse;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.TicketDetailResponse;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.TicketPageResponse;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tickets")
public class TicketController {
    private final CreateTicketUseCase service;
    private final QueryTicketsUseCase queries;
    private final AssignTicketUseCase assignments;
    private final ChangeTicketPriorityUseCase priorities;
    private final TransitionTicketUseCase transitions;
    private final AddTicketCommentUseCase comments;
    private final ManageAttachmentsUseCase attachments;
    private final TicketWebMapper mapper;

    public TicketController(CreateTicketUseCase service, QueryTicketsUseCase queries,
            AssignTicketUseCase assignments, ChangeTicketPriorityUseCase priorities,
            TransitionTicketUseCase transitions,
            AddTicketCommentUseCase comments, ManageAttachmentsUseCase attachments,
            TicketWebMapper mapper) {
        this.service = service;
        this.queries = queries;
        this.assignments = assignments;
        this.priorities = priorities;
        this.transitions = transitions;
        this.comments = comments;
        this.attachments = attachments;
        this.mapper = mapper;
    }

    @PostMapping("/{ticketId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse addComment(@PathVariable UUID ticketId,
            @Valid @RequestBody AddCommentRequest request,
            @RequestHeader("Idempotency-Key") String key, Authentication authentication) {
        return mapper.toResponse(comments.add(mapper.toCommand(ticketId, request), key,
                JwtPrincipal.id(authentication), JwtPrincipal.roles(authentication)));
    }

    @PostMapping("/{ticketId}/transition")
    public TicketDetailResponse transition(
            @PathVariable UUID ticketId,
            @Valid @RequestBody TransitionTicketRequest request,
            @RequestHeader("Idempotency-Key") String key,
            Authentication authentication) {
        var updated = transitions.transition(
                mapper.toCommand(ticketId, request), key,
                JwtPrincipal.id(authentication), JwtPrincipal.roles(authentication));
        return detailWithAttachments(updated.summary().id(), authentication);
    }

    @PostMapping("/{ticketId}/assign")
    public TicketDetailResponse assign(
            @PathVariable UUID ticketId,
            @Valid @RequestBody AssignTicketRequest request,
            @RequestHeader("Idempotency-Key") String key,
            Authentication authentication) {
        var updated = assignments.assign(
                mapper.toCommand(ticketId, request), key,
                JwtPrincipal.id(authentication), JwtPrincipal.roles(authentication));
        return detailWithAttachments(updated.summary().id(), authentication);
    }

    @PatchMapping("/{ticketId}/priority")
    public TicketDetailResponse changePriority(
            @PathVariable UUID ticketId,
            @Valid @RequestBody ChangePriorityRequest request,
            @RequestHeader("Idempotency-Key") String key,
            Authentication authentication) {
        UUID actorId = JwtPrincipal.id(authentication);
        var roles = JwtPrincipal.roles(authentication);
        var result = priorities.changePriority(mapper.toCommand(ticketId, request), key, actorId, roles);
        return mapper.toResponse(result, attachments.listReady(ticketId, actorId, roles));
    }

    @GetMapping
    public TicketPageResponse list(
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) Priority priority,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean breached,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        return mapper.toPage(queries.list(
                new TicketQuery(status, priority, categoryId, q, breached, page, size),
                JwtPrincipal.id(authentication), JwtPrincipal.roles(authentication)));
    }

    @GetMapping("/{ticketId}")
    public TicketDetailResponse get(@PathVariable UUID ticketId, Authentication authentication) {
        return detailWithAttachments(ticketId, authentication);
    }

    private TicketDetailResponse detailWithAttachments(UUID ticketId, Authentication authentication) {
        UUID actorId = JwtPrincipal.id(authentication);
        var roles = JwtPrincipal.roles(authentication);
        return mapper.toResponse(queries.get(ticketId, actorId, roles),
                attachments.listReady(ticketId, actorId, roles));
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
                        JwtPrincipal.id(authentication), JwtPrincipal.roles(authentication)));
    }
}
