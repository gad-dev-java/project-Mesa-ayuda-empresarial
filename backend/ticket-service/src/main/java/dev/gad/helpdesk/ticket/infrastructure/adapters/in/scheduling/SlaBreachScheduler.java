package dev.gad.helpdesk.ticket.infrastructure.adapters.in.scheduling;

import dev.gad.helpdesk.ticket.application.port.in.DetectSlaBreachesUseCase;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "helpdesk.sla.enabled", havingValue = "true")
public class SlaBreachScheduler {
    private final DetectSlaBreachesUseCase detector;

    public SlaBreachScheduler(DetectSlaBreachesUseCase detector) {
        this.detector = detector;
    }

    @Scheduled(fixedDelayString = "${helpdesk.sla.fixed-delay-ms:30000}")
    public void detect() {
        detector.detectDue();
    }
}
