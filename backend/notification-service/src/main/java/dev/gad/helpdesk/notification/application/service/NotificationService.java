package dev.gad.helpdesk.notification.application.service;

import dev.gad.helpdesk.notification.application.dto.NotificationPage;
import dev.gad.helpdesk.notification.application.exception.NotificationFailure;
import dev.gad.helpdesk.notification.application.port.in.NotificationInboxUseCase;
import dev.gad.helpdesk.notification.application.port.in.ProcessTicketEventUseCase;
import dev.gad.helpdesk.notification.application.port.out.NotificationStorePort;
import dev.gad.helpdesk.notification.domain.models.Notification;
import dev.gad.helpdesk.notification.domain.models.TicketEvent;
import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService implements ProcessTicketEventUseCase, NotificationInboxUseCase {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final Set<String> EVENT_TYPES = Set.of(
            "TicketCreated", "TicketAssigned", "TicketStatusChanged", "PublicCommentAdded", "TicketSlaBreached");
    private final NotificationStorePort store;
    private final Clock clock;

    public NotificationService(NotificationStorePort store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void process(TicketEvent event) {
        if (event == null || event.eventId() == null || event.schemaVersion() != 1
                || event.eventType() == null || !EVENT_TYPES.contains(event.eventType()) || event.ticketId() == null
                || event.occurredAt() == null || event.recipientUserIds() == null
                || event.recipientUserIds().stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Evento de ticket inválido");
        }
        String text = switch (event.eventType()) {
            case "TicketCreated" -> "Ticket creado";
            case "TicketAssigned" -> "Ticket asignado";
            case "TicketStatusChanged" -> "El estado del ticket cambió";
            case "PublicCommentAdded" -> "Nuevo comentario público";
            case "TicketSlaBreached" -> slaText(event);
            default -> throw new IllegalArgumentException("Tipo de evento no admitido");
        };
        List<Notification> items = new LinkedHashSet<>(event.recipientUserIds()).stream()
                .map(userId -> new Notification(UUID.randomUUID(), userId, event.ticketId(),
                        event.eventType(), text, event.occurredAt(), null))
                .toList();
        if (store.saveIfNew(event.eventId(), clock.instant(), items)) {
            log.info("Ticket event processed: eventId={} ticketId={} recipients={}",
                    event.eventId(), event.ticketId(), items.size());
        } else {
            log.info("Duplicate ticket event ignored: eventId={}", event.eventId());
        }
    }

    private static String slaText(TicketEvent event) {
        if (event.data() == null || event.data().get("dueAt") == null) {
            throw new IllegalArgumentException("Evento SLA sin vencimiento");
        }
        return switch (String.valueOf(event.data().get("kind"))) {
            case "FIRST_RESPONSE" -> "Venció el plazo de primera respuesta";
            case "RESOLUTION" -> "Venció el plazo de resolución";
            default -> throw new IllegalArgumentException("Tipo de incumplimiento SLA inválido");
        };
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationPage list(UUID userId, boolean unreadOnly, int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw NotificationFailure.invalidQuery();
        return store.findPage(userId, unreadOnly, page, size);
    }

    @Override
    @Transactional
    public void markRead(UUID userId, UUID notificationId) {
        if (!store.markRead(userId, notificationId, clock.instant())) {
            throw NotificationFailure.notFound();
        }
    }
}
