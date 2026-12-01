package dev.gad.helpdesk.ticket.application.service;

import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.application.dto.TicketPageView;
import dev.gad.helpdesk.ticket.application.dto.TicketQuery;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.policy.TicketAccessPolicy;
import dev.gad.helpdesk.ticket.application.port.out.TicketQueryPort;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

@Service
public class TicketQueryService {
    private final TicketQueryPort tickets;
    private final TicketAccessPolicy access = new TicketAccessPolicy();

    public TicketQueryService(TicketQueryPort tickets) {
        this.tickets = tickets;
    }

    @Transactional(readOnly = true)
    public TicketPageView list(TicketQuery query, UUID actorId, Set<String> roles) {
        requireReaderRole(roles);
        if (query.page() < 0 || query.size() < 1 || query.size() > 100
                || query.text() != null && query.text().length() > 100) {
            throw TicketFailure.invalidQuery();
        }
        String text = query.text() == null || query.text().isBlank() ? null : query.text().trim();
        return tickets.findPage(
                new TicketQuery(
                        query.status(), query.priority(), query.categoryId(), text,
                        query.page(), query.size()),
                actorId,
                roles);
    }

    @Transactional(readOnly = true)
    public TicketDetailView get(UUID ticketId, UUID actorId, Set<String> roles) {
        requireReaderRole(roles);
        TicketDetailView detail = tickets.findById(ticketId).orElseThrow(TicketFailure::notFound);
        var summary = detail.summary();
        if (!access.canRead(
                actorId.toString(), roles, summary.requesterId().toString(),
                summary.assigneeId() == null ? null : summary.assigneeId().toString())) {
            throw TicketFailure.notFound();
        }
        return detail;
    }

    private static void requireReaderRole(Set<String> roles) {
        if (!roles.contains("ADMIN") && !roles.contains("EMPLEADO") && !roles.contains("TECNICO")) {
            throw TicketFailure.forbidden();
        }
    }
}
