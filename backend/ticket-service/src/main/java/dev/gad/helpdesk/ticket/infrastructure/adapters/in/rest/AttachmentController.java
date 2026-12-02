package dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest;

import dev.gad.helpdesk.ticket.application.dto.PresignAttachmentCommand;
import dev.gad.helpdesk.ticket.application.port.in.ManageAttachmentsUseCase;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.request.PresignAttachmentRequest;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.AttachmentDownloadResponse;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.AttachmentResponse;
import dev.gad.helpdesk.ticket.infrastructure.adapters.in.rest.dto.response.PresignAttachmentResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tickets/{ticketId}/attachments")
public class AttachmentController {
    private final ManageAttachmentsUseCase attachments;
    private final TicketWebMapper mapper;

    public AttachmentController(ManageAttachmentsUseCase attachments, TicketWebMapper mapper) {
        this.attachments = attachments;
        this.mapper = mapper;
    }

    @PostMapping("/presign")
    public PresignAttachmentResponse presign(@PathVariable UUID ticketId,
            @Valid @RequestBody PresignAttachmentRequest request, Authentication authentication) {
        var signed = attachments.presign(new PresignAttachmentCommand(ticketId, request.fileName(),
                request.contentType(), request.sizeBytes()),
                JwtPrincipal.id(authentication), JwtPrincipal.roles(authentication));
        return new PresignAttachmentResponse(signed.attachmentId(), signed.upload().url(),
                signed.upload().headers(), signed.upload().expiresAt());
    }

    @PostMapping("/{attachmentId}/complete")
    public AttachmentResponse complete(@PathVariable UUID ticketId, @PathVariable UUID attachmentId,
            Authentication authentication) {
        return mapper.toResponse(attachments.complete(ticketId, attachmentId,
                JwtPrincipal.id(authentication), JwtPrincipal.roles(authentication)));
    }

    @GetMapping("/{attachmentId}/download-url")
    public AttachmentDownloadResponse download(@PathVariable UUID ticketId,
            @PathVariable UUID attachmentId, Authentication authentication) {
        var url = attachments.download(ticketId, attachmentId,
                JwtPrincipal.id(authentication), JwtPrincipal.roles(authentication));
        return new AttachmentDownloadResponse(url.url(), url.expiresAt());
    }
}
