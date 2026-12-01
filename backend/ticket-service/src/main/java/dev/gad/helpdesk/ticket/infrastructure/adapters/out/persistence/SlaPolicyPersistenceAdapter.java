package dev.gad.helpdesk.ticket.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.ticket.application.port.out.SlaPolicyPort;
import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.SlaPolicy;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class SlaPolicyPersistenceAdapter implements SlaPolicyPort {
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
}
