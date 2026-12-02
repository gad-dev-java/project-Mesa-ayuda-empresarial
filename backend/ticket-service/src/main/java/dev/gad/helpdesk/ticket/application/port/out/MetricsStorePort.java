package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.application.dto.MetricsOverviewView;
import java.time.Instant;
import java.time.LocalDate;

public interface MetricsStorePort {
    long currentRevision();

    MetricsOverviewView calculate(LocalDate from, LocalDate to, Instant calculatedAt);
}
