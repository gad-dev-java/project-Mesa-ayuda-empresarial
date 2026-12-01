package dev.gad.helpdesk.ticket.application.service;

import dev.gad.helpdesk.ticket.application.dto.CreateTicketCommand;
import dev.gad.helpdesk.ticket.application.dto.IdempotencyReservation;
import dev.gad.helpdesk.ticket.application.dto.TicketCreatedEvent;
import dev.gad.helpdesk.ticket.application.dto.TicketCreationResult;
import dev.gad.helpdesk.ticket.application.exception.TicketFailure;
import dev.gad.helpdesk.ticket.application.port.in.CreateTicketUseCase;
import dev.gad.helpdesk.ticket.application.port.out.CategoryStorePort;
import dev.gad.helpdesk.ticket.application.port.out.SlaPolicyPort;
import dev.gad.helpdesk.ticket.application.port.out.TicketCreationPort;
import dev.gad.helpdesk.ticket.domain.models.Category;
import dev.gad.helpdesk.ticket.domain.models.Ticket;
import dev.gad.helpdesk.ticket.domain.models.TicketContent;
import dev.gad.helpdesk.ticket.domain.models.TicketHistory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

@Service
public class TicketService implements CreateTicketUseCase {
    private final CategoryStorePort categories;
    private final SlaPolicyPort policies;
    private final TicketCreationPort tickets;
    private final Clock clock;

    public TicketService(
            CategoryStorePort categories,
            SlaPolicyPort policies,
            TicketCreationPort tickets,
            Clock clock) {
        this.categories = categories;
        this.policies = policies;
        this.tickets = tickets;
        this.clock = clock;
    }

    @Transactional
    @Override
    public TicketCreationResult create(
            CreateTicketCommand command, String key, UUID requesterId, Set<String> roles) {
        if (!roles.contains("EMPLEADO")) {
            throw TicketFailure.forbidden();
        }
        if (key == null || key.isBlank() || key.length() < 8 || key.length() > 128) {
            throw TicketFailure.invalidKey();
        }
        if (command.categoryId() == null || command.priority() == null) {
            throw TicketFailure.invalidInput();
        }
        TicketContent content = new TicketContent(command.title(), command.description());
        String requestHash = fingerprint(content, command.categoryId(), command.priority().name());
        IdempotencyReservation reservation = tickets.reserve(requesterId, key, requestHash);
        if (!reservation.requestHash().equals(requestHash)) {
            throw TicketFailure.idempotencyConflict();
        }
        if (!reservation.fresh()) {
            if (reservation.result() == null) {
                throw TicketFailure.incompleteIdempotency();
            }
            return reservation.result();
        }

        Category category =
                categories
                        .findById(command.categoryId())
                        .orElseThrow(TicketFailure::invalidCategory);
        if (!category.active()) {
            throw TicketFailure.inactiveCategory();
        }
        var policy =
                policies.findByPriority(command.priority())
                        .orElseThrow(TicketFailure::missingSlaPolicy);
        Ticket ticket =
                Ticket.create(
                        content, command.priority(), category.id(), requesterId, policy, clock);
        TicketCreationResult result =
                new TicketCreationResult(ticket, TicketHistory.created(ticket));
        tickets.save(result, TicketCreatedEvent.from(ticket));
        tickets.complete(requesterId, key, result);
        return result;
    }

    private static String fingerprint(TicketContent content, UUID categoryId, String priority) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            update(digest, content.title());
            update(digest, content.description());
            update(digest, categoryId.toString());
            update(digest, priority);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 no disponible", error);
        }
    }

    private static void update(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }
}
