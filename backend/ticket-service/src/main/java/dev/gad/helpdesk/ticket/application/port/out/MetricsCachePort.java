package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.application.dto.MetricsOverviewView;
import java.time.LocalDate;
import java.util.Optional;

public interface MetricsCachePort {
    Optional<MetricsOverviewView> find(long revision, LocalDate from, LocalDate to);

    void save(long revision, LocalDate from, LocalDate to, MetricsOverviewView value);
}
