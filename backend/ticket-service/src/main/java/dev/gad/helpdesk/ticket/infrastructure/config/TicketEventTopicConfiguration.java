package dev.gad.helpdesk.ticket.infrastructure.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "helpdesk.outbox.enabled", havingValue = "true")
public class TicketEventTopicConfiguration {
    @Bean
    NewTopic ticketEventsTopic() {
        return new NewTopic("ticket.events.v1", 1, (short) 1);
    }
}
