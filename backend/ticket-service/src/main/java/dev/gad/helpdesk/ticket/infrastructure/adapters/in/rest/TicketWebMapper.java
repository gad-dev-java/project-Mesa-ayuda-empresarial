package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.dto.CreateTicketCommand;
import dev.gad.helpdesk.ticket.application.dto.TicketCreationResult;
import dev.gad.helpdesk.ticket.domain.models.Ticket;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.CreateTicketRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.HistoryItemResponse;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.TicketDetailResponse;

import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface TicketWebMapper {
    CreateTicketCommand toCommand(CreateTicketRequest request);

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
                                history.createdAt())));
    }
}
