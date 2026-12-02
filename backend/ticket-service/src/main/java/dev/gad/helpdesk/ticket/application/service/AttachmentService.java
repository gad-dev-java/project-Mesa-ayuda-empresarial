package dev.gad.helpdesk.ticket.application.service;

import dev.gad.helpdesk.ticket.application.dto.AttachmentView;
import dev.gad.helpdesk.ticket.application.dto.PresignAttachmentCommand;
import dev.gad.helpdesk.ticket.application.dto.PresignedAttachment;
import dev.gad.helpdesk.ticket.application.dto.StoredObjectMetadata;
import dev.gad.helpdesk.ticket.application.dto.TemporaryUrl;
import dev.gad.helpdesk.ticket.application.dto.TicketAttachmentAccess;
import dev.gad.helpdesk.ticket.application.exception.AttachmentFailure;
import dev.gad.helpdesk.ticket.application.exception.AttachmentFailureReason;
import dev.gad.helpdesk.ticket.application.port.in.ManageAttachmentsUseCase;
import dev.gad.helpdesk.ticket.application.port.out.AttachmentObjectPort;
import dev.gad.helpdesk.ticket.application.port.out.AttachmentStorePort;
import dev.gad.helpdesk.ticket.application.policy.TicketAccessPolicy;
import dev.gad.helpdesk.ticket.domain.models.Attachment;
import dev.gad.helpdesk.ticket.domain.models.AttachmentState;
import dev.gad.helpdesk.ticket.domain.models.TicketStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AttachmentService implements ManageAttachmentsUseCase {
    private static final long MAX_SIZE = 10L * 1024 * 1024;
    private static final int MAX_COUNT = 5;
    private static final Duration UPLOAD_TTL = Duration.ofMinutes(5);
    private static final Duration DOWNLOAD_TTL = Duration.ofMinutes(2);
    private final AttachmentStorePort attachments;
    private final AttachmentObjectPort objects;
    private final Clock clock;
    private final TicketAccessPolicy access = new TicketAccessPolicy();

    public AttachmentService(AttachmentStorePort attachments, AttachmentObjectPort objects, Clock clock) {
        this.attachments = attachments;
        this.objects = objects;
        this.clock = clock;
    }

    @Override
    @Transactional
    public PresignedAttachment presign(PresignAttachmentCommand command, UUID actorId, Set<String> roles) {
        if (command.fileName() == null || command.fileName().isBlank()
                || command.fileName().strip().length() > 255
                || command.fileName().chars().anyMatch(Character::isISOControl)) {
            throw AttachmentFailure.invalidInput();
        }
        if (command.contentType() == null
                || !Set.of("image/png", "image/jpeg", "application/pdf").contains(command.contentType())
                || command.sizeBytes() < 1 || command.sizeBytes() > MAX_SIZE) {
            throw AttachmentFailure.unprocessable();
        }
        TicketAttachmentAccess ticket = authorized(command.ticketId(), actorId, roles, true);
        if (ticket.status() == TicketStatus.CLOSED) throw AttachmentFailure.conflict();
        Instant now = clock.instant();
        if (attachments.reservedCount(ticket.id(), now) >= MAX_COUNT) {
            throw AttachmentFailure.unprocessable();
        }
        UUID id = UUID.randomUUID();
        String key = ticket.id() + "/" + id;
        Instant expiresAt = now.plus(UPLOAD_TTL);
        TemporaryUrl upload = objects.presignUpload(key, command.contentType(), UPLOAD_TTL, expiresAt);
        attachments.save(new Attachment(id, ticket.id(), actorId, command.fileName().strip(),
                command.contentType(), command.sizeBytes(), null, key, AttachmentState.PENDING,
                now, expiresAt, null));
        return new PresignedAttachment(id, upload);
    }

    @Override
    @Transactional(noRollbackFor = AttachmentFailure.class)
    public AttachmentView complete(UUID ticketId, UUID attachmentId, UUID actorId, Set<String> roles) {
        authorized(ticketId, actorId, roles, true);
        Attachment attachment = attachments.find(ticketId, attachmentId)
                .orElseThrow(AttachmentFailure::notFound);
        if (!attachment.uploaderId().equals(actorId)) throw AttachmentFailure.notFound();
        if (attachment.isReady()) return view(attachment);
        if (attachment.state() != AttachmentState.PENDING
                || !clock.instant().isBefore(attachment.uploadExpiresAt())) {
            throw AttachmentFailure.conflict();
        }
        Optional<StoredObjectMetadata> head = objects.headOriginal(attachment.objectKey());
        if (head.isEmpty()) throw AttachmentFailure.conflict();
        StoredObjectMetadata stored = head.get();
        if (stored.sizeBytes() != attachment.declaredSize() || stored.sizeBytes() > MAX_SIZE
                || !attachment.contentType().equals(stored.contentType())
                || !objects.matchesSignature(attachment.objectKey(), attachment.contentType())) {
            objects.deleteOriginal(attachment.objectKey());
            attachments.markRejected(attachment.id());
            throw AttachmentFailure.unprocessable();
        }
        if (!attachments.markReady(attachment.id(), stored.sizeBytes(), clock.instant())) {
            throw AttachmentFailure.conflict();
        }
        return view(attachments.find(ticketId, attachmentId).orElseThrow(AttachmentFailure::notFound));
    }

    @Override
    @Transactional(readOnly = true)
    public TemporaryUrl download(UUID ticketId, UUID attachmentId, UUID actorId, Set<String> roles) {
        authorized(ticketId, actorId, roles, false);
        Attachment attachment = attachments.find(ticketId, attachmentId)
                .filter(Attachment::isReady).orElseThrow(AttachmentFailure::notFound);
        Instant expiresAt = clock.instant().plus(DOWNLOAD_TTL);
        return objects.presignDownload(attachment.objectKey(), DOWNLOAD_TTL, expiresAt);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AttachmentView> listReady(UUID ticketId, UUID actorId, Set<String> roles) {
        authorized(ticketId, actorId, roles, false);
        return attachments.findReady(ticketId).stream().map(this::view).toList();
    }

    private AttachmentView view(Attachment attachment) {
        Instant expiresAt = clock.instant().plus(DOWNLOAD_TTL);
        Optional<TemporaryUrl> thumbnail = Optional.empty();
        if (attachment.isImage()) {
            try {
                thumbnail = objects.presignThumbnailIfExists(
                        attachment.objectKey(), DOWNLOAD_TTL, expiresAt);
            } catch (AttachmentFailure error) {
                if (error.reason() != AttachmentFailureReason.STORAGE_UNAVAILABLE) throw error;
            }
        }
        return new AttachmentView(attachment.id(), attachment.fileName(), attachment.contentType(),
                attachment.actualSize(), attachment.createdAt(), thumbnail.isPresent(),
                thumbnail.map(TemporaryUrl::url).orElse(null));
    }

    private TicketAttachmentAccess authorized(UUID ticketId, UUID actorId, Set<String> roles, boolean lock) {
        if (ticketId == null || actorId == null || roles == null) throw AttachmentFailure.invalidInput();
        if (!roles.contains("ADMIN") && !roles.contains("EMPLEADO") && !roles.contains("TECNICO")) {
            throw AttachmentFailure.forbidden();
        }
        TicketAttachmentAccess ticket = attachments.ticket(ticketId, lock)
                .orElseThrow(AttachmentFailure::notFound);
        if (!access.canRead(actorId.toString(), roles, ticket.requesterId().toString(),
                ticket.assigneeId() == null ? null : ticket.assigneeId().toString())) {
            throw AttachmentFailure.notFound();
        }
        return ticket;
    }
}
