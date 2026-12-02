package dev.gad.helpdesk.ticket.application.port.out;

import dev.gad.helpdesk.ticket.application.dto.StoredObjectMetadata;
import dev.gad.helpdesk.ticket.application.dto.TemporaryUrl;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

public interface AttachmentObjectPort {
    TemporaryUrl presignUpload(String key, String contentType, Duration duration, Instant expiresAt);

    Optional<StoredObjectMetadata> headOriginal(String key);

    boolean matchesSignature(String key, String contentType);

    void deleteOriginal(String key);

    TemporaryUrl presignDownload(String key, Duration duration, Instant expiresAt);

    Optional<TemporaryUrl> presignThumbnailIfExists(String key, Duration duration, Instant expiresAt);
}
