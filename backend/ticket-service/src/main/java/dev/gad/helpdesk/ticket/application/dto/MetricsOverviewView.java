package dev.gad.helpdesk.ticket.application.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

public record MetricsOverviewView(
        Instant calculatedAt, long total, Map<String, Long> byStatus,
        Map<String, Long> byPriority, long responseBreached,
        long resolutionBreached, BigDecimal averageResolutionMinutes) {}
