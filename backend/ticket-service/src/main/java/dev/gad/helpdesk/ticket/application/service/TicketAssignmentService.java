package dev.gad.helpdesk.ticket.application.service;

import dev.gad.helpdesk.ticket.application.dto.AssignTicketCommand;
import dev.gad.helpdesk.ticket.application.dto.AssignmentReservation;
import dev.gad.helpdesk.ticket.application.dto.Technician;
import dev.gad.helpdesk.ticket.application.dto.TicketAssignedEvent;
import dev.gad.helpdesk.ticket.application.dto.TicketDetailView;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.port.in.AssignTicketUseCase;
import dev.gad.helpdesk.ticket.application.port.in.ListTechniciansUseCase;
import dev.gad.helpdesk.ticket.application.port.out.TechnicianDirectoryPort;
import dev.gad.helpdesk.ticket.application.port.out.TicketAssignmentPort;
import dev.gad.helpdesk.ticket.application.port.out.TicketQueryPort;
import dev.gad.helpdesk.ticket.domain.models.TicketAssignment;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;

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
public class TicketAssignmentService implements AssignTicketUseCase, ListTechniciansUseCase {
    private final TechnicianDirectoryPort directory;
    private final TicketAssignmentPort assignments;
    private final TicketQueryPort queries;
    private final Clock clock;

    public TicketAssignmentService(
            TechnicianDirectoryPort directory, TicketAssignmentPort assignments,
            TicketQueryPort queries, Clock clock) {
        this.directory = directory;
        this.assignments = assignments;
        this.queries = queries;
        this.clock = clock;
    }

    @Override
    public List<Technician> technicians(Set<String> roles) {
        requireAdmin(roles);
        return directory.activeTechnicians();
    }

    @Transactional
    @Override
    public TicketDetailView assign(
            AssignTicketCommand command, String key, UUID actorId, Set<String> roles) {
        requireAdmin(roles);
        if (command.ticketId() == null || command.assigneeId() == null
                || command.expectedVersion() < 0) {
            throw TicketFailure.invalidInput();
        }
        if (key == null || key.isBlank() || key.length() < 8 || key.length() > 128) {
            throw TicketFailure.invalidKey();
        }

        String hash = fingerprint(command);
        AssignmentReservation reservation = assignments.reserve(actorId, key, hash);
        if (!reservation.requestHash().equals(hash)) {
            throw TicketFailure.idempotencyConflict();
        }
        if (!reservation.fresh()) {
            if (reservation.result() == null) {
                throw TicketFailure.incompleteIdempotency();
            }
            return reservation.result();
        }

        TicketAssignment before =
                assignments.findById(command.ticketId()).orElseThrow(TicketFailure::notFound);
        if (before.version() != command.expectedVersion()) {
            throw TicketFailure.assignmentConflict();
        }
        TicketAssignment after = before.assign(command.assigneeId());
        if (!directory.isActiveTechnician(command.assigneeId())) {
            throw TicketFailure.invalidTechnician();
        }
        TicketHistory history =
                TicketHistory.assigned(
                        command.ticketId(), actorId, before.assigneeId(),
                        command.assigneeId(), clock);
        TicketAssignedEvent event =
                TicketAssignedEvent.from(
                        command.ticketId(), actorId, command.assigneeId(),
                        before.assigneeId(), history.createdAt());
        assignments.save(before, after, history, event);
        TicketDetailView result =
                queries.findById(command.ticketId(), true).orElseThrow(TicketFailure::notFound);
        assignments.complete(actorId, key, result);
        return result;
    }

    private static void requireAdmin(Set<String> roles) {
        if (!roles.contains("ADMIN")) {
            throw TicketFailure.forbidden();
        }
    }

    private static String fingerprint(AssignTicketCommand command) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : List.of(
                    command.ticketId().toString(), command.assigneeId().toString(),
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
