package dev.gad.helpdesk.ticket.infrastructure.adapters.in.scheduling;

import dev.gad.helpdesk.ticket.application.port.in.PublishOutboxUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "helpdesk.outbox.enabled", havingValue = "true")
public class OutboxScheduler {
    private final PublishOutboxUseCase publisher;

    public OutboxScheduler(PublishOutboxUseCase publisher) {
        this.publisher = publisher;
    }

    @Scheduled(fixedDelayString = "${helpdesk.outbox.fixed-delay-ms:2000}")
    public void publish() {
        publisher.publishPending();
    }
}
