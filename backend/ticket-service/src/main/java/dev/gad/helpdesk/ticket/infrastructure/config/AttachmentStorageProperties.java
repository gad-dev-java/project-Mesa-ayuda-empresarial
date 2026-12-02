package dev.gad.helpdesk.ticket.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "helpdesk.attachments")
public record AttachmentStorageProperties(String region, String internalEndpoint,
        String publicEndpoint, String originalsBucket, String thumbnailsBucket,
        String accessKey, String secretKey) {}
