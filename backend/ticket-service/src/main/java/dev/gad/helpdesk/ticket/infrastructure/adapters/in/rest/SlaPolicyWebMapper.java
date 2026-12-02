package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.dto.SlaPolicyView;
import dev.gad.helpdesk.ticket.application.dto.UpdateSlaPolicyCommand;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.UpdateSlaPolicyRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.SlaPolicyResponse;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface SlaPolicyWebMapper {
    UpdateSlaPolicyCommand toCommand(UpdateSlaPolicyRequest request);

    SlaPolicyResponse toResponse(SlaPolicyView policy);
}
