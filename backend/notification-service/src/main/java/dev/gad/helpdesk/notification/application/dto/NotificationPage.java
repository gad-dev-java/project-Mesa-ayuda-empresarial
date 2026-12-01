package dev.gad.helpdesk.notification.application.dto;

import dev.gad.helpdesk.notification.domain.models.Notification;
import java.util.List;

public record NotificationPage(List<Notification> items, int page, int size, long total) {}
