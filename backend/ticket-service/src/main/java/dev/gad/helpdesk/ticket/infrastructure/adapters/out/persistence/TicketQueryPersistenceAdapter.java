package dev.gad.helpdesk.ticket.infrastructure.adapters.out.persistence;

import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.application.dto.TicketPageView;
import dev.gad.helpdesk.ticket.application.dto.TicketQuery;
import dev.gad.helpdesk.ticket.application.dto.TicketSummaryView;
import dev.gad.helpdesk.ticket.application.port.out.TicketQueryPort;
import dev.gad.helpdesk.ticket.domain.models.Priority;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;
import dev.gad.helpdesk.ticket.domain.models.TicketComment;
import dev.gad.helpdesk.ticket.domain.models.CommentVisibility;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
public class TicketQueryPersistenceAdapter implements TicketQueryPort {
    private static final RowMapper<TicketSummaryView> SUMMARY_MAPPER =
            (rs, row) ->
                    new TicketSummaryView(
                            rs.getObject("id", UUID.class),
                            rs.getString("title"),
                            TicketStatus.valueOf(rs.getString("status")),
                            Priority.valueOf(rs.getString("priority")),
                            rs.getObject("category_id", UUID.class),
                            rs.getObject("requester_id", UUID.class),
                            rs.getObject("assignee_id", UUID.class),
                            instant(rs, "created_at"),
                            instant(rs, "response_due_at"),
                            instant(rs, "resolution_due_at"),
                            instant(rs, "first_responded_at"),
                            instant(rs, "resolved_at"),
                            rs.getBoolean("response_breached"),
                            rs.getBoolean("resolution_breached"),
                            rs.getLong("version"));

    private final NamedParameterJdbcTemplate jdbc;

    public TicketQueryPersistenceAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public TicketPageView findPage(TicketQuery query, UUID actorId, Set<String> roles) {
        MapSqlParameterSource parameters = new MapSqlParameterSource();
        List<String> predicates = new ArrayList<>();
        if (!roles.contains("ADMIN")) {
            List<String> visible = new ArrayList<>();
            if (roles.contains("EMPLEADO")) {
                visible.add("t.requester_id = :actorId");
            }
            if (roles.contains("TECNICO")) {
                visible.add("t.assignee_id = :actorId");
            }
            predicates.add("(" + String.join(" OR ", visible) + ")");
            parameters.addValue("actorId", actorId);
        }
        if (query.status() != null) {
            predicates.add("t.status = :status");
            parameters.addValue("status", query.status().name());
        }
        if (query.priority() != null) {
            predicates.add("t.priority = :priority");
            parameters.addValue("priority", query.priority().name());
        }
        if (query.categoryId() != null) {
            predicates.add("t.category_id = :categoryId");
            parameters.addValue("categoryId", query.categoryId());
        }
        if (query.text() != null) {
            predicates.add("(t.title ILIKE :text ESCAPE '!' OR t.description ILIKE :text ESCAPE '!')");
            parameters.addValue("text", "%" + escapeLike(query.text()) + "%");
        }
        if (query.breached()) {
            predicates.add("(t.response_breached = TRUE OR t.resolution_breached = TRUE)");
        }
        String where = predicates.isEmpty() ? "" : " WHERE " + String.join(" AND ", predicates);
        long total =
                jdbc.queryForObject("SELECT count(*) FROM ticket t" + where, parameters, Long.class);
        parameters.addValue("size", query.size());
        parameters.addValue("offset", (long) query.page() * query.size());
        List<TicketSummaryView> items =
                jdbc.query(
                        "SELECT t.* FROM ticket t" + where
                                + " ORDER BY t.created_at DESC, t.id DESC LIMIT :size OFFSET :offset",
                        parameters,
                        SUMMARY_MAPPER);
        return new TicketPageView(items, query.page(), query.size(), total);
    }

    @Override
    public Optional<TicketDetailView> findById(UUID ticketId, boolean includeInternal) {
        MapSqlParameterSource parameters = new MapSqlParameterSource("ticketId", ticketId);
        List<TicketDetailView> tickets =
                jdbc.query(
                        "SELECT t.* FROM ticket t WHERE t.id = :ticketId",
                        parameters,
                        (rs, row) ->
                                new TicketDetailView(
                                        SUMMARY_MAPPER.mapRow(rs, row), rs.getString("description"),
                                        List.of(), List.of()));
        if (tickets.isEmpty()) {
            return Optional.empty();
        }
        List<TicketHistory> history =
                jdbc.query(
                        """
                        SELECT id, ticket_id, actor_id, action, old_value, new_value, reason, created_at
                        FROM ticket_history WHERE ticket_id = :ticketId
                        """ + (includeInternal ? "" : " AND action <> 'INTERNAL_NOTE_ADDED'")
                                + " ORDER BY created_at ASC, id ASC",
                        parameters,
                        (rs, row) ->
                                new TicketHistory(
                                        rs.getObject("id", UUID.class),
                                        rs.getObject("ticket_id", UUID.class),
                                        rs.getObject("actor_id", UUID.class),
                                        rs.getString("action"),
                                        rs.getString("old_value"),
                                        rs.getString("new_value"),
                                        rs.getString("reason"),
                                        instant(rs, "created_at")));
        TicketDetailView ticket = tickets.getFirst();
        String commentSql = """
                SELECT id, ticket_id, author_id, body, visibility, created_at
                FROM ticket_comment WHERE ticket_id = :ticketId
                """ + (includeInternal ? "" : " AND visibility = 'PUBLIC'")
                + " ORDER BY created_at ASC, id ASC";
        List<TicketComment> comments = jdbc.query(commentSql, parameters, (rs, row) ->
                new TicketComment(rs.getObject("id", UUID.class), rs.getObject("ticket_id", UUID.class),
                        rs.getObject("author_id", UUID.class), rs.getString("body"),
                        CommentVisibility.valueOf(rs.getString("visibility")), instant(rs, "created_at")));
        return Optional.of(new TicketDetailView(ticket.summary(), ticket.description(), comments, history));
    }

    private static String escapeLike(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
