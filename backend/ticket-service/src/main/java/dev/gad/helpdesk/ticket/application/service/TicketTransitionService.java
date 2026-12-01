package dev.gad.helpdesk.ticket.application.service;

import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.application.dto.TicketStatusChangedEvent;
import dev.gad.helpdesk.ticket.application.dto.TicketTransitionReservation;
import dev.gad.helpdesk.ticket.application.dto.TransitionTicketCommand;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.policy.TicketAccessPolicy;
import dev.gad.helpdesk.ticket.application.policy.TicketTransitionPolicy;
import dev.gad.helpdesk.ticket.application.port.in.TransitionTicketUseCase;
import dev.gad.helpdesk.ticket.application.port.out.TicketQueryPort;
import dev.gad.helpdesk.ticket.application.port.out.TicketTransitionPort;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;
import dev.gad.helpdesk.ticket.domain.models.TicketLifecycle;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class TicketTransitionService implements TransitionTicketUseCase {
    private final TicketTransitionPort transitions;
    private final TicketQueryPort queries;
    private final Clock clock;
    private final TicketAccessPolicy access = new TicketAccessPolicy();
    private final TicketTransitionPolicy policy = new TicketTransitionPolicy();

    public TicketTransitionService(
            TicketTransitionPort transitions, TicketQueryPort queries, Clock clock) {
        this.transitions = transitions;
        this.queries = queries;
        this.clock = clock;
    }

    @Transactional
    @Override
    public TicketDetailView transition(
            TransitionTicketCommand command, String key, UUID actorId, Set<String> roles) {
        if (command.ticketId() == null || command.newStatus() == null
                || command.expectedVersion() < 0 || command.reason() != null
                && command.reason().length() > 500) {
            throw TicketFailure.invalidInput();
        }
        if (key == null || key.isBlank() || key.length() < 8 || key.length() > 128) {
            throw TicketFailure.invalidKey();
        }

        String reason = command.reason() == null || command.reason().isBlank()
                ? null : command.reason().strip();
        TicketLifecycle before = transitions.findById(command.ticketId())
                .orElseThrow(TicketFailure::notFound);
        if (!access.canRead(actorId.toString(), roles,
                before.requesterId().toString(),
                before.assigneeId() == null ? null : before.assigneeId().toString())) {
            throw TicketFailure.forbidden();
        }

        String hash = fingerprint(command, reason);
        TicketTransitionReservation reservation = transitions.reserve(actorId, key, hash);
        if (!reservation.requestHash().equals(hash)) {
            throw TicketFailure.idempotencyConflict();
        }
        if (!reservation.fresh()) {
            if (reservation.result() == null) {
                throw TicketFailure.incompleteIdempotency();
            }
            return reservation.result();
        }

        if (before.version() != command.expectedVersion()) {
            throw TicketFailure.transitionConflict();
        }
        Instant occurredAt = clock.instant();
        TicketLifecycle after = before.transition(command.newStatus(), occurredAt);
        policy.requireAllowed(before, command.newStatus(), actorId, roles);
        TicketHistory history = TicketHistory.statusChanged(
                before.id(), actorId, before.status(), after.status(), reason, occurredAt);
        TicketStatusChangedEvent event = TicketStatusChangedEvent.from(
                before, after, actorId, occurredAt);
        transitions.save(before, after, history, event);
        TicketDetailView result = queries.findById(before.id(), roles.contains("ADMIN")
                || roles.contains("TECNICO") && actorId.equals(before.assigneeId()))
                .orElseThrow(TicketFailure::notFound);
        transitions.complete(actorId, key, result);
        return result;
    }

    private static String fingerprint(TransitionTicketCommand command, String reason) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : List.of(
                    command.ticketId().toString(), command.newStatus().name(),
                    reason == null ? "" : reason,
                    Long.toString(command.expectedVersion()))) {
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
