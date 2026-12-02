package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

public record MetricsOverviewResponse(
        Instant calculatedAt, long total, Map<String, Long> byStatus,
        Map<String, Long> byPriority, long responseBreached,
        long resolutionBreached, BigDecimal averageResolutionMinutes) {}
