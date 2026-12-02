package dev.gad.helpdesk.ticket.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.ticket.application.dto.MetricsOverviewView;
import dev.gad.helpdesk.ticket.application.port.out.MetricsStorePort;
import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MetricsPersistenceAdapter implements MetricsStorePort {
    private static final String IN_RANGE = " WHERE created_at >= ? AND created_at < ?";
    private final JdbcTemplate jdbc;

    public MetricsPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long currentRevision() {
        return jdbc.queryForObject("SELECT revision FROM ticket_metrics_revision WHERE id = 1", Long.class);
    }

    @Override
    public MetricsOverviewView calculate(LocalDate from, LocalDate to, Instant calculatedAt) {
        Timestamp start = Timestamp.from(from.atStartOfDay().toInstant(ZoneOffset.UTC));
        Timestamp end = Timestamp.from(to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC));
        Map<String, Object> totals = jdbc.queryForMap("""
                SELECT count(*) AS total,
                       count(*) FILTER (WHERE response_breached) AS response_breached,
                       count(*) FILTER (WHERE resolution_breached) AS resolution_breached,
                       round(avg(extract(epoch FROM (resolved_at - created_at)) / 60)
                           FILTER (WHERE status IN ('RESOLVED', 'CLOSED') AND resolved_at IS NOT NULL), 2)
                           AS average_resolution_minutes
                FROM ticket
                """ + IN_RANGE, start, end);
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (TicketStatus status : TicketStatus.values()) {
            byStatus.put(status.name(), 0L);
        }
        jdbc.query("SELECT status, count(*) AS quantity FROM ticket" + IN_RANGE + " GROUP BY status",
                (rs, row) -> Map.entry(rs.getString("status"), rs.getLong("quantity")), start, end)
                .forEach(entry -> byStatus.put(entry.getKey(), entry.getValue()));
        Map<String, Long> byPriority = new LinkedHashMap<>();
        for (Priority priority : Priority.values()) {
            byPriority.put(priority.name(), 0L);
        }
        jdbc.query("SELECT priority, count(*) AS quantity FROM ticket" + IN_RANGE + " GROUP BY priority",
                (rs, row) -> Map.entry(rs.getString("priority"), rs.getLong("quantity")), start, end)
                .forEach(entry -> byPriority.put(entry.getKey(), entry.getValue()));
        return new MetricsOverviewView(calculatedAt,
                ((Number) totals.get("total")).longValue(), byStatus, byPriority,
                ((Number) totals.get("response_breached")).longValue(),
                ((Number) totals.get("resolution_breached")).longValue(),
                (BigDecimal) totals.get("average_resolution_minutes"));
    }
}
