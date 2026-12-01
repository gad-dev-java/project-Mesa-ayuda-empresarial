package dev.gad.helpdesk.notification.infrastructure.adapters.in.rest.dto.response;

import java.util.List;

public record NotificationPageResponse(List<NotificationResponse> items, int page, int size, long total) {}
