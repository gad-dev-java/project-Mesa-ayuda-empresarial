package dev.gad.helpdesk.ticket.application.service;

import dev.gad.helpdesk.ticket.application.dto.MetricsOverviewView;
import dev.gad.helpdesk.ticket.application.exception.InvalidMetricsRangeException;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.port.in.QueryMetricsUseCase;
import dev.gad.helpdesk.ticket.application.port.out.MetricsCachePort;
import dev.gad.helpdesk.ticket.application.port.out.MetricsStorePort;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MetricsService implements QueryMetricsUseCase {
    private static final Logger log = LoggerFactory.getLogger(MetricsService.class);
    private final MetricsStorePort store;
    private final MetricsCachePort cache;
    private final Clock clock;

    public MetricsService(MetricsStorePort store, MetricsCachePort cache, Clock clock) {
        this.store = store;
        this.cache = cache;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MetricsOverviewView overview(LocalDate from, LocalDate to, Set<String> roles) {
        if (roles == null || !roles.contains("ADMIN")) {
            throw TicketFailure.forbidden();
        }
        if (from == null || to == null || from.isAfter(to)
                || from.getYear() < 1 || to.getYear() > 9999) {
            throw new InvalidMetricsRangeException();
        }
        long revision = store.currentRevision();
        try {
            var cached = cache.find(revision, from, to);
            if (cached.isPresent()) {
                return cached.get();
            }
        } catch (RuntimeException error) {
            log.warn("Metrics cache read unavailable: cause={}", error.getClass().getSimpleName());
        }
        MetricsOverviewView calculated = store.calculate(from, to, clock.instant());
        try {
            cache.save(revision, from, to, calculated);
        } catch (RuntimeException error) {
            log.warn("Metrics cache write unavailable: cause={}", error.getClass().getSimpleName());
        }
        return calculated;
    }
}
