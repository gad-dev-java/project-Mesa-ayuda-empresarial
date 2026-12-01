package dev.gad.helpdesk.notification.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.notification.application.dto.NotificationPage;
import dev.gad.helpdesk.notification.domain.models.Notification;
import dev.gad.helpdesk.notification.infrastructure.adapters.in.rest.dto.response.NotificationPageResponse;
import dev.gad.helpdesk.notification.infrastructure.adapters.in.rest.dto.response.NotificationResponse;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface NotificationWebMapper {
    NotificationResponse toResponse(Notification notification);

    NotificationPageResponse toResponse(NotificationPage page);
}
