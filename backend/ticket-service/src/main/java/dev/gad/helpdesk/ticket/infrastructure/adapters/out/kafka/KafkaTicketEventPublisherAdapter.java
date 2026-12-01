package dev.gad.helpdesk.ticket.infrastructure.adapters.out.kafka;

import dev.gad.helpdesk.ticket.application.port.out.TicketEventPublisherPort;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class KafkaTicketEventPublisherAdapter implements TicketEventPublisherPort {
    private final KafkaTemplate<String, String> kafka;

    public KafkaTicketEventPublisherAdapter(KafkaTemplate<String, String> kafka) {
        this.kafka = kafka;
    }

    @Override
    public void publish(UUID ticketId, String payload) {
        try {
            kafka.send("ticket.events.v1", ticketId.toString(), payload).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Publicación Kafka interrumpida", error);
        } catch (Exception error) {
            throw new IllegalStateException("Kafka no confirmó el evento", error);
        }
    }
}
