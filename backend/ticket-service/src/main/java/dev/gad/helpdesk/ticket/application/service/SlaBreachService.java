package dev.gad.helpdesk.ticket.application.service;

import dev.gad.helpdesk.ticket.application.port.in.DetectSlaBreachesUseCase;
import dev.gad.helpdesk.ticket.application.port.out.SlaBreachPort;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SlaBreachService implements DetectSlaBreachesUseCase {
    private static final Logger log = LoggerFactory.getLogger(SlaBreachService.class);
    private final SlaBreachPort breaches;
    private final Clock clock;

    public SlaBreachService(SlaBreachPort breaches, Clock clock) {
        this.breaches = breaches;
        this.clock = clock;
    }

    @Override
    @Transactional
    public int detectDue() {
        Instant now = clock.instant();
        int recorded = 0;
        for (var candidate : breaches.lockDue(now, 50)) {
            for (var kind : candidate.dueKinds(now)) {
                breaches.record(candidate, kind, now);
                recorded++;
            }
        }
        if (recorded > 0) {
            log.info("SLA detection completed: breaches={}", recorded);
        }
        return recorded;
    }
}
