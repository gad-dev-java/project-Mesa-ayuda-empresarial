package dev.gad.helpdesk.ticket.application.port.in;

import dev.gad.helpdesk.ticket.application.dto.AttachmentView;
import dev.gad.helpdesk.ticket.application.dto.PresignAttachmentCommand;
import dev.gad.helpdesk.ticket.application.dto.PresignedAttachment;
import dev.gad.helpdesk.ticket.application.dto.TemporaryUrl;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface ManageAttachmentsUseCase {
    PresignedAttachment presign(PresignAttachmentCommand command, UUID actorId, Set<String> roles);

    AttachmentView complete(UUID ticketId, UUID attachmentId, UUID actorId, Set<String> roles);

    TemporaryUrl download(UUID ticketId, UUID attachmentId, UUID actorId, Set<String> roles);

    List<AttachmentView> listReady(UUID ticketId, UUID actorId, Set<String> roles);
}
