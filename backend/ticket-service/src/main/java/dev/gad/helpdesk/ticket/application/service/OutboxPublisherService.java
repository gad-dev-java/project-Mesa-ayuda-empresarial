package dev.gad.helpdesk.ticket.application.service;

import dev.gad.helpdesk.ticket.application.dto.PendingOutboxEvent;
import dev.gad.helpdesk.ticket.application.port.in.PublishOutboxUseCase;
import dev.gad.helpdesk.ticket.application.port.out.OutboxStorePort;
import dev.gad.helpdesk.ticket.application.port.out.TicketEventPublisherPort;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class OutboxPublisherService implements PublishOutboxUseCase {
    private static final Logger log = LoggerFactory.getLogger(OutboxPublisherService.class);
    private final OutboxStorePort outbox;
    private final TicketEventPublisherPort publisher;
    private final Clock clock;

    public OutboxPublisherService(OutboxStorePort outbox, TicketEventPublisherPort publisher, Clock clock) {
        this.outbox = outbox;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Override
    public void publishPending() {
        for (PendingOutboxEvent event : outbox.findPending(50)) {
            try {
                publisher.publish(event.ticketId(), event.payload());
                outbox.markPublished(event.id(), clock.instant());
                log.info("Outbox event published: eventId={} ticketId={}", event.id(), event.ticketId());
            } catch (RuntimeException error) {
                log.warn("Outbox publish deferred: eventId={} ticketId={} cause={}",
                        event.id(), event.ticketId(), error.getClass().getSimpleName());
                break;
            }
        }
    }
}
