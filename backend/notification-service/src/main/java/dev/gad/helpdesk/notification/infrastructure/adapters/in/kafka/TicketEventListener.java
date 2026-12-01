package dev.gad.helpdesk.notification.infrastructure.adapters.in.kafka;

import dev.gad.helpdesk.notification.application.port.in.ProcessTicketEventUseCase;
import dev.gad.helpdesk.notification.domain.models.TicketEvent;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class TicketEventListener {
    private final ProcessTicketEventUseCase processor;
    private final ObjectMapper json;

    public TicketEventListener(ProcessTicketEventUseCase processor, ObjectMapper json) {
        this.processor = processor;
        this.json = json;
    }

    @KafkaListener(topics = "ticket.events.v1")
    public void receive(String payload) {
        processor.process(json.readValue(payload, TicketEvent.class));
    }
}
