package dev.gad.helpdesk.ticket.application.service;

import dev.gad.helpdesk.ticket.application.dto.AddCommentCommand;
import dev.gad.helpdesk.ticket.application.dto.CommentReservation;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.policy.TicketAccessPolicy;
import dev.gad.helpdesk.ticket.application.port.in.AddTicketCommentUseCase;
import dev.gad.helpdesk.ticket.application.port.out.TicketCommentPort;
import dev.gad.helpdesk.ticket.domain.models.CommentVisibility;
import dev.gad.helpdesk.ticket.domain.models.TicketComment;
import dev.gad.helpdesk.ticket.domain.models.TicketLifecycle;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class TicketCommentService implements AddTicketCommentUseCase {
    private final TicketCommentPort comments;
    private final Clock clock;
    private final TicketAccessPolicy access = new TicketAccessPolicy();

    public TicketCommentService(TicketCommentPort comments, Clock clock) {
        this.comments = comments;
        this.clock = clock;
    }

    @Transactional
    @Override
    public TicketComment add(AddCommentCommand command, String key, UUID actorId, Set<String> roles) {
        if (command.ticketId() == null || command.body() == null || command.body().isBlank()
                || command.body().strip().length() > 5000 || command.visibility() == null) {
            throw TicketFailure.invalidInput();
        }
        if (key == null || key.isBlank() || key.length() < 8 || key.length() > 128) {
            throw TicketFailure.invalidKey();
        }
        TicketLifecycle ticket = comments.lockTicket(command.ticketId()).orElseThrow(TicketFailure::notFound);
        if (!access.canRead(actorId.toString(), roles, ticket.requesterId().toString(),
                ticket.assigneeId() == null ? null : ticket.assigneeId().toString())) {
            throw TicketFailure.notFound();
        }
        boolean admin = roles.contains("ADMIN");
        boolean technician = roles.contains("TECNICO") && actorId.equals(ticket.assigneeId());
        boolean requester = roles.contains("EMPLEADO") && actorId.equals(ticket.requesterId());
        if (command.visibility() == CommentVisibility.INTERNAL && !admin && !technician
                || command.visibility() == CommentVisibility.PUBLIC && !admin && !technician && !requester) {
            throw TicketFailure.forbidden();
        }
        String body = command.body().strip();
        String hash = fingerprint(command.ticketId(), command.visibility(), body);
        CommentReservation reservation = comments.reserve(actorId, key, hash);
        if (!reservation.requestHash().equals(hash)) {
            throw TicketFailure.idempotencyConflict();
        }
        if (!reservation.fresh()) {
            if (reservation.result() == null) {
                throw TicketFailure.incompleteIdempotency();
            }
            return reservation.result();
        }
        if (ticket.status() == TicketStatus.CLOSED) {
            throw TicketFailure.commentConflict();
        }
        TicketComment comment = new TicketComment(UUID.randomUUID(), ticket.id(), actorId,
                body, command.visibility(), clock.instant());
        boolean firstResponse = command.visibility() == CommentVisibility.PUBLIC && (admin || technician);
        LinkedHashSet<UUID> recipients = new LinkedHashSet<>();
        if (command.visibility() == CommentVisibility.PUBLIC) {
            if (requester && !admin && !technician) {
                if (ticket.assigneeId() != null) recipients.add(ticket.assigneeId());
            } else {
                recipients.add(ticket.requesterId());
            }
            recipients.remove(actorId);
        }
        comments.save(comment, ticket, firstResponse, List.copyOf(recipients));
        comments.complete(actorId, key, comment);
        return comment;
    }

    private static String fingerprint(UUID ticketId, CommentVisibility visibility, String body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : List.of(ticketId.toString(), visibility.name(), body)) {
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
