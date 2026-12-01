package dev.gad.helpdesk.notification.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.notification.application.exception.NotificationFailure;
import dev.gad.helpdesk.notification.application.port.in.NotificationInboxUseCase;
import dev.gad.helpdesk.notification.infrastructure.adapters.in.rest.dto.response.NotificationPageResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationInboxUseCase inbox;
    private final NotificationWebMapper mapper;

    public NotificationController(NotificationInboxUseCase inbox, NotificationWebMapper mapper) {
        this.inbox = inbox;
        this.mapper = mapper;
    }

    @GetMapping
    public NotificationPageResponse list(@RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, Authentication authentication) {
        return mapper.toResponse(inbox.list(userId(authentication), unreadOnly, page, size));
    }

    @PatchMapping("/{notificationId}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@PathVariable UUID notificationId, Authentication authentication) {
        inbox.markRead(userId(authentication), notificationId);
    }

    private static UUID userId(Authentication authentication) {
        try {
            return UUID.fromString(((JwtAuthenticationToken) authentication).getToken().getSubject());
        } catch (IllegalArgumentException | ClassCastException | NullPointerException error) {
            throw NotificationFailure.invalidUser();
        }
    }
}
