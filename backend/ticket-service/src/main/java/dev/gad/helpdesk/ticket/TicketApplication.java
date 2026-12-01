package dev.gad.helpdesk.ticket;

import dev.gad.helpdesk.auth.HealthController;
import dev.gad.helpdesk.auth.SecurityConfiguration;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@EnableScheduling
@Import({SecurityConfiguration.class, HealthController.class})
public class TicketApplication {
    public static void main(String[] args) {
        SpringApplication.run(TicketApplication.class, args);
    }
}
