package dev.gad.helpdesk.ticket.infrastructure.config;

import java.net.URI;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration
@EnableConfigurationProperties(AttachmentStorageProperties.class)
public class AttachmentStorageConfiguration {
    @Bean
    S3Client attachmentS3Client(AttachmentStorageProperties properties) {
        var builder = S3Client.builder().region(Region.of(properties.region()))
                .credentialsProvider(credentials(properties))
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .serviceConfiguration(s3Configuration());
        if (properties.internalEndpoint() != null && !properties.internalEndpoint().isBlank()) {
            builder.endpointOverride(URI.create(properties.internalEndpoint()));
        }
        return builder.build();
    }

    @Bean
    S3Presigner attachmentS3Presigner(AttachmentStorageProperties properties) {
        var builder = S3Presigner.builder().region(Region.of(properties.region()))
                .credentialsProvider(credentials(properties)).serviceConfiguration(s3Configuration());
        if (properties.publicEndpoint() != null && !properties.publicEndpoint().isBlank()) {
            builder.endpointOverride(URI.create(properties.publicEndpoint()));
        }
        return builder.build();
    }

    private static S3Configuration s3Configuration() {
        return S3Configuration.builder().pathStyleAccessEnabled(true)
                .checksumValidationEnabled(false).build();
    }

    private static AwsCredentialsProvider credentials(AttachmentStorageProperties properties) {
        if (properties.accessKey() != null && !properties.accessKey().isBlank()
                && properties.secretKey() != null && !properties.secretKey().isBlank()) {
            return StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()));
        }
        return DefaultCredentialsProvider.create();
    }
}
