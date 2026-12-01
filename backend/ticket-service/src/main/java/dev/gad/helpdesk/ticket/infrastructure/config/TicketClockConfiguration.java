package dev.gad.helpdesk.ticket.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class TicketClockConfiguration {
    @Bean
    Clock ticketClock() {
        return Clock.systemUTC();
    }
}
