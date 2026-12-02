package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.dto.MetricsOverviewView;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.MetricsOverviewResponse;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface MetricsWebMapper {
    MetricsOverviewResponse toResponse(MetricsOverviewView metrics);
}
