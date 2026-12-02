package dev.gad.helpdesk.ticket.application.service;

import dev.gad.helpdesk.ticket.application.dto.ChangeTicketPriorityCommand;
import dev.gad.helpdesk.ticket.application.dto.PriorityChangeReservation;
import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.port.in.ChangeTicketPriorityUseCase;
import dev.gad.helpdesk.ticket.application.port.out.TicketPriorityPort;
import dev.gad.helpdesk.ticket.application.port.out.TicketQueryPort;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;
import dev.gad.helpdesk.ticket.domain.models.TicketPriorityChange;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class TicketPriorityService implements ChangeTicketPriorityUseCase {
    private final TicketPriorityPort priorities;
    private final TicketQueryPort queries;
    private final Clock clock;

    public TicketPriorityService(TicketPriorityPort priorities, TicketQueryPort queries, Clock clock) {
        this.priorities = priorities;
        this.queries = queries;
        this.clock = clock;
    }

    @Transactional
    @Override
    public TicketDetailView changePriority(
            ChangeTicketPriorityCommand command, String key, UUID actorId, Set<String> roles) {
        if (roles == null || !roles.contains("ADMIN")) {
            throw TicketFailure.forbidden();
        }
        if (command == null || command.ticketId() == null || command.priority() == null
                || command.reason() == null || command.reason().isBlank()
                || command.reason().length() > 500 || command.expectedVersion() < 0) {
            throw TicketFailure.invalidInput();
        }
        if (key == null || key.isBlank() || key.length() < 8 || key.length() > 128) {
            throw TicketFailure.invalidKey();
        }
        String reason = command.reason().strip();
        String hash = fingerprint(command, reason);
        PriorityChangeReservation reservation = priorities.reserve(actorId, key, hash);
        if (!reservation.requestHash().equals(hash)) {
            throw TicketFailure.idempotencyConflict();
        }
        if (!reservation.fresh()) {
            if (reservation.result() == null) {
                throw TicketFailure.incompleteIdempotency();
            }
            return reservation.result();
        }

        TicketPriorityChange before = priorities.lockById(command.ticketId())
                .orElseThrow(TicketFailure::notFound);
        if (before.version() != command.expectedVersion()) {
            throw TicketFailure.priorityConflict();
        }
        TicketPriorityChange after = before.changeTo(command.priority());
        if (after != before) {
            TicketHistory history = TicketHistory.priorityChanged(
                    before.ticketId(), actorId, before.priority(), after.priority(),
                    reason, clock.instant());
            priorities.save(before, after, history);
        }
        TicketDetailView result = queries.findById(before.ticketId(), true)
                .orElseThrow(TicketFailure::notFound);
        priorities.complete(actorId, key, result);
        return result;
    }

    private static String fingerprint(ChangeTicketPriorityCommand command, String reason) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : List.of(command.ticketId().toString(), command.priority().name(),
                    reason, Long.toString(command.expectedVersion()))) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
                digest.update(bytes);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 no disponible", error);
        }
    }
}
