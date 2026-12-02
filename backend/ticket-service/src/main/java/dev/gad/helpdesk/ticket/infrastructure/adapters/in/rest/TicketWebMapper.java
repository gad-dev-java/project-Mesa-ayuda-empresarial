package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.dto.CreateTicketCommand;
import dev.gad.helpdesk.ticket.application.dto.ChangeTicketPriorityCommand;
import dev.gad.helpdesk.ticket.application.dto.AddCommentCommand;
import dev.gad.helpdesk.ticket.application.dto.AttachmentView;
import dev.gad.helpdesk.ticket.application.dto.AssignTicketCommand;
import dev.gad.helpdesk.ticket.application.dto.Technician;
import dev.gad.helpdesk.ticket.application.dto.TransitionTicketCommand;
import dev.gad.helpdesk.ticket.application.dto.TicketCreationResult;
import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.application.dto.TicketPageView;
import dev.gad.helpdesk.ticket.application.dto.TicketSummaryView;
import dev.gad.helpdesk.ticket.domain.models.Ticket;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;
import dev.gad.helpdesk.ticket.domain.models.TicketComment;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.AddCommentRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.ChangePriorityRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.CommentResponse;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.AttachmentResponse;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.CreateTicketRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.AssignTicketRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.TransitionTicketRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.HistoryItemResponse;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.TicketDetailResponse;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.TicketPageResponse;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.TicketSummaryResponse;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.TechnicianResponse;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

import java.util.List;
import java.util.UUID;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface TicketWebMapper {
    CreateTicketCommand toCommand(CreateTicketRequest request);

    TechnicianResponse toResponse(Technician technician);

    CommentResponse toResponse(TicketComment comment);

    @Mapping(target = "state", constant = "READY")
    AttachmentResponse toResponse(AttachmentView attachment);

    default AddCommentCommand toCommand(UUID ticketId, AddCommentRequest request) {
        return new AddCommentCommand(ticketId, request.body(), request.visibility());
    }

    default AssignTicketCommand toCommand(UUID ticketId, AssignTicketRequest request) {
        return new AssignTicketCommand(ticketId, request.assigneeId(), request.expectedVersion());
    }

    default ChangeTicketPriorityCommand toCommand(UUID ticketId, ChangePriorityRequest request) {
        return new ChangeTicketPriorityCommand(
                ticketId, request.priority(), request.reason(), request.expectedVersion());
    }

    default TransitionTicketCommand toCommand(UUID ticketId, TransitionTicketRequest request) {
        return new TransitionTicketCommand(
                ticketId, request.newStatus(), request.reason(), request.expectedVersion());
    }

    TicketSummaryResponse toSummary(TicketSummaryView summary);

    default TicketPageResponse toPage(TicketPageView page) {
        return new TicketPageResponse(
                page.items().stream().map(this::toSummary).toList(),
                page.page(), page.size(), page.total());
    }

    default TicketDetailResponse toResponse(TicketDetailView detail) {
        return toResponse(detail, List.of());
    }

    default TicketDetailResponse toResponse(TicketDetailView detail, List<AttachmentView> attachments) {
        TicketSummaryView ticket = detail.summary();
        return new TicketDetailResponse(
                ticket.id(), ticket.title(), detail.description(), ticket.status(),
                ticket.priority(), ticket.categoryId(), ticket.requesterId(), ticket.assigneeId(),
                ticket.createdAt(), ticket.responseDueAt(), ticket.resolutionDueAt(),
                ticket.firstRespondedAt(), ticket.resolvedAt(), ticket.responseBreached(),
                ticket.resolutionBreached(), ticket.version(),
                detail.comments().stream().map(this::toResponse).toList(),
                attachments.stream().map(this::toResponse).toList(),
                detail.history().stream()
                        .map(history -> new HistoryItemResponse(
                                history.id(), history.action(), history.actorId(),
                                history.oldValue(), history.newValue(), history.reason(), history.createdAt()))
                        .toList());
    }

    default TicketDetailResponse toResponse(TicketCreationResult result) {
        Ticket ticket = result.ticket();
        TicketHistory history = result.history();
        return new TicketDetailResponse(
                ticket.id(),
                ticket.title(),
                ticket.description(),
                ticket.status(),
                ticket.priority(),
                ticket.categoryId(),
                ticket.requesterId(),
                null,
                ticket.createdAt(),
                ticket.responseDueAt(),
                ticket.resolutionDueAt(),
                null,
                null,
                false,
                false,
                0,
                List.of(),
                List.of(),
                List.of(
                        new HistoryItemResponse(
                                history.id(),
                                history.action(),
                                history.actorId(),
                                history.oldValue(),
                                history.newValue(),
                                history.reason(),
                                history.createdAt())));
    }
}
