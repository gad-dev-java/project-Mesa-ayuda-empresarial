package dev.gad.helpdesk.ticket.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.ticket.application.dto.SlaPolicyView;
import dev.gad.helpdesk.ticket.application.port.out.SlaPolicyPort;
import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.SlaPolicy;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class SlaPolicyPersistenceAdapter implements SlaPolicyPort {
    private static final RowMapper<SlaPolicyView> VIEW_MAPPER = (rs, row) -> view(rs);
    private final JdbcTemplate jdbc;

    public SlaPolicyPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<SlaPolicy> findByPriority(Priority priority) {
        return jdbc
                .query(
                        "SELECT response_minutes, resolution_minutes FROM sla_policy WHERE priority = ?",
                        (rs, row) ->
                                new SlaPolicy(
                                        priority,
                                        rs.getInt("response_minutes"),
                                        rs.getInt("resolution_minutes")),
                        priority.name())
                .stream()
                .findFirst();
    }

    @Override
    public List<SlaPolicyView> findAll() {
        return jdbc.query("""
                SELECT priority, response_minutes, resolution_minutes, updated_at
                FROM sla_policy
                ORDER BY CASE priority WHEN 'LOW' THEN 0 WHEN 'MEDIUM' THEN 1
                    WHEN 'HIGH' THEN 2 ELSE 3 END
                """, VIEW_MAPPER);
    }

    @Override
    public SlaPolicyView upsert(SlaPolicy policy, Instant updatedAt) {
        return jdbc.queryForObject("""
                INSERT INTO sla_policy (priority, response_minutes, resolution_minutes, updated_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (priority) DO UPDATE SET
                    response_minutes = EXCLUDED.response_minutes,
                    resolution_minutes = EXCLUDED.resolution_minutes,
                    updated_at = EXCLUDED.updated_at
                RETURNING priority, response_minutes, resolution_minutes, updated_at
                """, VIEW_MAPPER, policy.priority().name(), policy.responseMinutes(),
                policy.resolutionMinutes(), Timestamp.from(updatedAt));
    }

    private static SlaPolicyView view(ResultSet rs) throws SQLException {
        return new SlaPolicyView(Priority.valueOf(rs.getString("priority")),
                rs.getInt("response_minutes"), rs.getInt("resolution_minutes"),
                rs.getTimestamp("updated_at").toInstant());
    }
}
