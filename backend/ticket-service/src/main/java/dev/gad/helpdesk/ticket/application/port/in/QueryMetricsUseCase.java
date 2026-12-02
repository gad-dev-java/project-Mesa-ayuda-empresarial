package dev.gad.helpdesk.ticket.application.port.in;

import dev.gad.helpdesk.ticket.application.dto.MetricsOverviewView;
import java.time.LocalDate;
import java.util.Set;

public interface QueryMetricsUseCase {
    MetricsOverviewView overview(LocalDate from, LocalDate to, Set<String> roles);
}
