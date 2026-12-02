package dev.gad.helpdesk.ticket.infrastructure.adapters.out.s3;

import dev.gad.helpdesk.ticket.application.dto.StoredObjectMetadata;
import dev.gad.helpdesk.ticket.application.dto.TemporaryUrl;
import dev.gad.helpdesk.ticket.application.exception.AttachmentFailure;
import dev.gad.helpdesk.ticket.application.port.out.AttachmentObjectPort;
import dev.gad.helpdesk.ticket.infrastructure.config.AttachmentStorageProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Arrays;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

@Component
public class S3AttachmentObjectAdapter implements AttachmentObjectPort {
    private final S3Client s3;
    private final S3Presigner presigner;
    private final AttachmentStorageProperties properties;

    public S3AttachmentObjectAdapter(S3Client s3, S3Presigner presigner,
            AttachmentStorageProperties properties) {
        this.s3 = s3;
        this.presigner = presigner;
        this.properties = properties;
    }

    @Override
    public TemporaryUrl presignUpload(String key, String contentType, Duration duration, Instant expiresAt) {
        try {
            var request = PutObjectRequest.builder().bucket(properties.originalsBucket())
                    .key(key).contentType(contentType).build();
            var signed = presigner.presignPutObject(PutObjectPresignRequest.builder()
                    .signatureDuration(duration).putObjectRequest(request).build());
            return new TemporaryUrl(signed.url().toURI(),
                    Map.of("Content-Type", contentType), expiresAt);
        } catch (Exception error) {
            throw AttachmentFailure.storageUnavailable();
        }
    }

    @Override
    public Optional<StoredObjectMetadata> headOriginal(String key) {
        return head(properties.originalsBucket(), key)
                .map(value -> new StoredObjectMetadata(value.contentLength(), value.contentType()));
    }

    @Override
    public boolean matchesSignature(String key, String contentType) {
        try {
            byte[] bytes = s3.getObjectAsBytes(GetObjectRequest.builder()
                    .bucket(properties.originalsBucket()).key(key).range("bytes=0-7").build())
                    .asByteArray();
            byte[] expected = switch (contentType) {
                case "image/png" -> new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
                case "image/jpeg" -> new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff};
                case "application/pdf" -> new byte[]{0x25, 0x50, 0x44, 0x46, 0x2d};
                default -> new byte[0];
            };
            return expected.length > 0 && bytes.length >= expected.length
                    && Arrays.equals(expected, Arrays.copyOf(bytes, expected.length));
        } catch (SdkException error) {
            throw AttachmentFailure.storageUnavailable();
        }
    }

    @Override
    public void deleteOriginal(String key) {
        try {
            s3.deleteObject(DeleteObjectRequest.builder().bucket(properties.originalsBucket())
                    .key(key).build());
        } catch (SdkException error) {
            throw AttachmentFailure.storageUnavailable();
        }
    }

    @Override
    public TemporaryUrl presignDownload(String key, Duration duration, Instant expiresAt) {
        return presignGet(properties.originalsBucket(), key, duration, expiresAt);
    }

    @Override
    public Optional<TemporaryUrl> presignThumbnailIfExists(String key, Duration duration, Instant expiresAt) {
        return head(properties.thumbnailsBucket(), key)
                .map(ignored -> presignGet(properties.thumbnailsBucket(), key, duration, expiresAt));
    }

    private Optional<HeadObjectResponse> head(String bucket, String key) {
        try {
            return Optional.of(s3.headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build()));
        } catch (S3Exception error) {
            if (error.statusCode() == 404) return Optional.empty();
            throw AttachmentFailure.storageUnavailable();
        } catch (SdkException error) {
            throw AttachmentFailure.storageUnavailable();
        }
    }

    private TemporaryUrl presignGet(String bucket, String key, Duration duration, Instant expiresAt) {
        try {
            var request = GetObjectRequest.builder().bucket(bucket).key(key).build();
            var signed = presigner.presignGetObject(GetObjectPresignRequest.builder()
                    .signatureDuration(duration).getObjectRequest(request).build());
            return new TemporaryUrl(signed.url().toURI(), Map.of(), expiresAt);
        } catch (Exception error) {
            throw AttachmentFailure.storageUnavailable();
        }
    }
}
